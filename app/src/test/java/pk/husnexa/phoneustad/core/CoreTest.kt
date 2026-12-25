package pk.husnexa.phoneustad.core

import org.junit.Assert.*
import org.junit.Test

class CoreTest {
    @Test fun newerVersionIsByNumber() {
        assertTrue(Release.isNewer("0.10", "0.9")); assertTrue(Release.isNewer("1.0", "0.2-prototype")); assertTrue(Release.isNewer("0.2.1", "0.2"))
        assertFalse(Release.isNewer("0.2", "0.2")); assertFalse(Release.isNewer("0.2.0", "0.2")); assertFalse(Release.isNewer("0.1", "0.2"))
    }
    @Test fun updateOnlyFromTheExpectedPlace() {
        val f = "https://github.com/a/b/releases/download/"
        val old = "https://github.com/a/old/releases/download/"; val at = listOf(f, old)
        val sum = "sha256:" + "a".repeat(64)
        assertEquals("1.2", Release.of("v1.2", f + "v1.2/x.apk", 10, sum, at)!!.version)
        assertNotNull(Release.of("v1.2", old + "v1.2/x.apk", 10, sum, at))
        for (bad in listOf("https://evil.example/x.apk", "http://github.com/a/b/releases/download/v1/x.apk", f + "../../../c/d/x.apk", f + "v1/x.exe", f + "v1/x.apk?y=.apk"))
            assertNull(bad, Release.of("v1.2", bad, 10, sum, at))
        assertNull(Release.of("latest", f + "x.apk", 10, sum, at)); assertNull(Release.of("v1", f + "x.apk", 0, sum, at))
        assertNull(Release.of("v1", f + "x.apk", Release.MAX_SIZE + 1, sum, at)); assertNull(Release.of("v1", f + "x.apk", 10, "sha256:zz", at))
    }
    @Test fun everyTopicHasLessonsAndEveryLessonHasSteps() {
        for (p in Topic.entries) assertTrue(p.name, p.lessons.isNotEmpty())
        for (l in Lesson.entries) { val s = Ready.of(l); assertEquals(l.name, l.name.endsWith("_MORE"), s == null); if (s != null) assertFalse(l.name, s.last().maybe) }
    }
    @Test fun everySentenceIsUsed() = assertEquals(Say.entries.toSet(), Lesson.entries.flatMap { Ready.of(it) ?: emptyList() }.map { it.say }.toSet())
    private val sound = byteArrayOf(0, 0, 0, 1) + "ftypM4A ".toByteArray() + ByteArray(50) { it.toByte() }
    private fun refused(b: ByteArray) = try { GuideFile.read(b); false } catch (_: java.io.IOException) { true }
    @Test fun familyLessonsComeBackAsTheyWereSent() {
        val all = GuideFile.read(GuideFile.write(listOf(Guide(Lesson.CALL, listOf(Voice(sound, 700), Voice(ByteArray(0), 0))), Guide(Lesson.ALARM, listOf(Voice(sound, 0))))))
        assertEquals(listOf(Lesson.CALL, Lesson.ALARM), all.map { it.lesson })
        assertArrayEquals(sound, all[0].steps[0].sound); assertEquals(700, all[0].steps[0].startMs); assertEquals(0, all[0].steps[1].sound.size)
    }
    @Test fun brokenFamilyFilesAreRefused() {
        val ok = GuideFile.write(Guide(Lesson.CALL, listOf(Voice(sound, 700))))
        for (n in ok.indices) assertTrue("cut at $n", refused(ok.copyOf(n)))
        assertTrue(refused(ok + 1))
        assertTrue(refused(ok.copyOf().also { it[0] = 0 }))
        try { GuideFile.read(ok.copyOf().also { it[4] = 9 }); fail() } catch (_: NewerGuide) {}
        // Whatever bytes are changed: refused, or still only voice within the limits. Never a crash.
        val r = java.util.Random(7)
        repeat(20_000) { val b = ok.copyOf(); repeat(1 + r.nextInt(4)) { b[r.nextInt(b.size)] = r.nextInt().toByte() }; refused(b) }
        for (bad in listOf(Voice(ByteArray(40), 0), Voice(sound, -1), Voice(sound, 60_001), Voice(sound + ByteArray(GuideFile.MAX_VOICE), 0)))
            assertThrows(java.io.IOException::class.java) { GuideFile.write(Guide(Lesson.CALL, listOf(bad))) }
        assertThrows(java.io.IOException::class.java) { GuideFile.write(Guide(Lesson.CALL, List(21) { Voice(sound, 0) })) }
        assertThrows(java.io.IOException::class.java) { GuideFile.write(listOf(Guide(Lesson.CALL, listOf(Voice(sound, 0))), Guide(Lesson.CALL, listOf(Voice(sound, 0))))) }
    }
    @Test fun lessonsOfTheOldAppKeepTheirVoice() {
        val b = java.io.ByteArrayOutputStream()
        java.io.DataOutputStream(b).run {
            writeInt(0x4157415A); writeByte(2); writeByte(1); writeUTF("WA_MESSAGE"); writeByte(2)
            writeByte(0); writeUTF("com.whatsapp:id/send"); writeUTF("SEND"); writeUTF("android.widget.ImageButton"); writeByte(2); writeShort(1); writeShort(4); writeFloat(.5f); writeFloat(.9f)
            writeInt(100); writeInt(sound.size); write(sound)
            writeByte(1); writeInt(0); writeInt(sound.size); write(sound)
        }
        val g = GuideFile.read(b.toByteArray()).single()
        assertEquals(Lesson.WA_MESSAGE, g.lesson); assertEquals(listOf(100, 0), g.steps.map { it.startMs }); assertArrayEquals(sound, g.steps[1].sound)
    }
    @Test fun everyLanguageHasEverySentenceAndName() {
        val dirs = java.io.File("src/main/res").listFiles()!!.filter { java.io.File(it, "strings.xml").exists() }
        assertEquals(18, dirs.size)
        val names = ArrayList<Set<String>>()
        for (d in dirs) {
            val all = Regex("<string name=\"(\\w+)\"[^>]*>(.*?)</string>").findAll(java.io.File(d, "strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }
            fun size(k: String) = all.getValue(k).split('|').onEach { assertTrue(d.name + k, it.isNotBlank()) }.size
            assertEquals(d.name, Say.entries.size, size("steps"))
            assertEquals(d.name, Lesson.entries.size, size("lessons"))
            assertEquals(d.name, Topic.entries.size, size("topics"))
            names += all.keys - "app_name"
        }
        assertEquals("every language has the same texts", 1, names.toSet().size)
    }
}
