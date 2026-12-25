package pk.husnexa.phoneustad.core

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class CoreTest {
    private fun node(
        id: String? = null, c: Concept? = null, box: Box = Box(900, 2200, 1000, 2300),
        list: Boolean = false, cls: String = "android.widget.ImageButton", path: List<Int> = listOf(0, 1, 2),
    ) = UiNode(id, c, cls, path, box, true, list)

    private fun screen(vararg n: UiNode, w: Int = 1080, h: Int = 2400) = Screen("com.whatsapp", true, w, h, n.toList())
    private fun found(m: Match) = (m as Match.Found).node
    private val attach = node("input_attach_button", Concept.ATTACH, Box(700, 2200, 800, 2300))
    private val send = node("send", Concept.SEND)
    private fun clues(n: UiNode) = StepMaker.clues(screen(n), n)!!
    private fun button(n: UiNode) = Step(Kind.BUTTON, clues(n), byteArrayOf(), 0)
    private val choose = Step(Kind.CHOOSE, null, byteArrayOf(), 0)
    private val voice = byteArrayOf(0, 0, 0, 1) + "ftypM4A ".toByteArray()

    // --- names and privacy ---
    @Test fun sameButtonNameInOtherLanguages() {
        for (s in listOf("Send", " SEND ", "بھیجیں", "\u200Fارسال کریں", "भेजें", "إرسال")) assertEquals(s, Concept.SEND, Concept.of(s))
    }
    @Test fun personalTextIsNeverAConcept() {
        for (s in listOf("Ali Bhai", "Send me the photo", "Camera wala", "", null, "x".repeat(5000))) assertNull(Concept.of(s))
    }
    @Test fun noLabelBelongsToTwoButtons() {
        val all = Concept.entries.flatMap { c -> c.labels.toList() }
        assertEquals(all.size, all.toSet().size)
        Concept.entries.forEach { c -> c.labels.forEach { assertEquals(c, Concept.of(it)) } }
    }
    @Test fun chatOrPhotoIsChooseYourself() {
        val row = node("contact_row", list = true)
        assertNull(StepMaker.clues(screen(row), row))
    }
    @Test fun knownButtonInsideAGridIsStillAButton() {
        val g = node(null, Concept.GALLERY, list = true)
        assertEquals(Concept.GALLERY, StepMaker.clues(screen(g), g)!!.concept)
    }
    @Test fun controlWithoutReliableClueIsChooseYourself() {
        val n = node()
        assertNull(StepMaker.clues(screen(n), n))
    }
    @Test fun repeatedIdIsNotAClue() {
        val a = node("x", Concept.SEND)
        assertNull(StepMaker.clues(screen(a, node("x", box = Box(0, 0, 9, 9))), a)!!.viewId)
    }
    @Test fun idNames() {
        assertEquals("send", StepMaker.idName("com.whatsapp.w4b:id/send"))
        assertNull(StepMaker.idName("com.whatsapp:id/name_removed"))
        assertNull(StepMaker.idName("Ali Bhai 0300"))
        assertEquals("input_attach_button", StepMaker.idName("com.whatsapp:id/input_attach_button_start_vr"))
    }

    // --- finding the button on another phone ---
    @Test fun smallerPhoneOtherPlaceAndClass() {
        val there = node("send", Concept.SEND, Box(600, 1100, 700, 1200), cls = "android.view.View", path = listOf(4))
        assertEquals(there, found(Matcher.find(clues(send), screen(there, attach, w = 720, h = 1280))))
    }
    @Test fun otherLanguageUnknownNameUsesId() {
        val there = node("send", null)
        assertEquals(there, found(Matcher.find(clues(send), screen(there))))
    }
    @Test fun otherVersionWithoutIdsUsesName() {
        val there = node(null, Concept.SEND)
        assertEquals(there, found(Matcher.find(clues(send), screen(there, node(null, Concept.CAMERA)))))
    }
    @Test fun neverAButtonThatOnlySitsInTheSamePlace() {
        assertEquals(Match.None, Matcher.find(clues(send), screen(node("mic", null))))
    }
    @Test fun nameContradictionBeatsSameId() {
        assertEquals(Match.None, Matcher.find(clues(send), screen(node("send", Concept.VOICE_NOTE))))
    }
    @Test fun twoEqualButtonsAreNotGuessed() {
        val c = Clues(null, Concept.SEND, "x", listOf(), .5f, .5f)
        val m = Matcher.find(c, screen(node(null, Concept.SEND, Box(0, 1150, 100, 1250)), node(null, Concept.SEND, Box(980, 1150, 1080, 1250))))
        assertEquals(Match.Unsure, m)
    }
    @Test fun idAndNameTogetherBeatNameOnly() {
        assertEquals(send, found(Matcher.find(clues(send), screen(node(null, Concept.SEND, Box(900, 2100, 1000, 2190)), send))))
    }
    @Test fun nothingInOtherAppsOrPrivateScreens() {
        assertEquals(Match.None, Matcher.find(clues(send), screen(send).copy(allowed = false)))
        assertEquals(Match.None, Matcher.find(clues(send), screen(send).copy(sensitive = true)))
    }

    // --- file ---
    @Test fun fileRoundTrip() {
        val g = GuideFile.read(GuideFile.write(Guide(Lesson.WA_PHOTO, listOf(Step(Kind.BUTTON, clues(send), voice, 700), choose)))).single()
        assertEquals(Lesson.WA_PHOTO, g.lesson)
        assertEquals(clues(send), g.steps[0].clues)
        assertArrayEquals(voice, g.steps[0].voice)
        assertEquals(700, g.steps[0].voiceStartMs)
        assertEquals(Kind.CHOOSE, g.steps[1].kind)
    }
    private fun refuses(b: ByteArray) = try { GuideFile.read(b); fail("accepted a bad file") } catch (_: IOException) {}
    @Test fun badFilesAreRefused() {
        val good = GuideFile.write(Guide(Lesson.WA_PHOTO, listOf(Step(Kind.BUTTON, clues(send), voice, 0))))
        refuses(ByteArray(0)); refuses(ByteArray(GuideFile.MAX_FILE + 1)); refuses("hello".toByteArray())
        refuses(good + 0)
        for (n in good.indices) refuses(good.copyOf(n))
    }
    @Test fun damagedFilesNeverCrash() {
        val good = GuideFile.write(Guide(Lesson.WA_PHOTO, listOf(Step(Kind.BUTTON, clues(send), voice, 0), choose)))
        val rnd = java.util.Random(7)
        repeat(20_000) {
            val b = good.clone()
            repeat(1 + rnd.nextInt(4)) { b[rnd.nextInt(b.size)] = rnd.nextInt().toByte() }
            try { GuideFile.read(b) } catch (_: IOException) {}
        }
    }
    @Test fun voiceMustBeASoundFile() {
        try { GuideFile.write(Guide(Lesson.WA_PHOTO, listOf(Step(Kind.CHOOSE, null, ByteArray(50), 0)))); fail() } catch (_: IOException) {}
    }

    // --- playback ---
    private var t = 0L
    private fun Player.see(s: Screen?, times: Int = 2) = repeat(times) { t += 500; onScreen(s, t) }

    @Test fun fullRun() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(choose, button(attach), button(send))))
        p.see(screen(node(list = true))); assertEquals(Show.Choose, p.show)
        assertTrue(p.onTap(node(list = true)))
        p.see(screen(attach)); assertEquals(Show.Point(attach.box), p.show)
        assertTrue(p.onTap(attach))
        p.see(screen(send)); assertTrue(p.onTap(send))
        assertEquals(Show.Finished, p.show)
        assertTrue(p.report.all { it.how == How.TAPPED })
    }
    @Test fun wrongTapDoesNotAdvance() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.see(screen(attach, send))
        assertFalse(p.onTap(send)); assertEquals(0, p.index)
        assertEquals(listOf(true, false), p.report.map { it.reached })
    }
    @Test fun wrongScreenHidesPointerAtOnceThenSaysSo() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach))))
        p.see(screen(attach))
        p.see(screen(node("other")), 1); assertEquals(Show.Searching, p.show)
        p.see(screen(node("other")), 9); assertEquals(Show.NotFound, p.show)
        p.see(screen(attach)); assertEquals(Show.Point(attach.box), p.show)
    }
    @Test fun leavingTheAppSaysSo() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach))))
        p.see(screen(attach))
        p.see(screen().copy(allowed = false), 1); assertEquals(Show.Searching, p.show)
        p.see(null, 6); assertEquals(Show.OtherApp, p.show)
    }
    @Test fun movingButtonIsNotPointedAt() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(send))))
        for (y in 0..5) { p.see(screen(send.copy(box = Box(0, y * 100, 90, y * 100 + 90))), 1); assertFalse(p.show is Show.Point) }
    }
    @Test fun tapNotReportedButNextScreenArrived() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.see(screen(attach)); p.onTouch(); p.see(screen(send))
        assertEquals(1, p.index); assertEquals(How.SCREEN_CHANGED, p.report[0].how)
    }
    @Test fun screenChangeWithoutTouchDoesNotAdvance() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.see(screen(attach)); p.see(screen(send), 3)
        assertEquals(0, p.index)
    }
    @Test fun unreportedChoiceIsAskedAbout() {
        val list = screen(node("back"), node(list = true))
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(choose, button(send))))
        p.see(list, 6); assertEquals(Show.Choose, p.show)
        p.onTouch(); p.see(list, 6); assertEquals(Show.Choose, p.show) // only scrolled
        p.see(screen(attach), 6); assertEquals(Show.AskDone, p.show)
        p.see(list, 1); assertEquals(Show.Choose, p.show)
    }
    @Test fun shortGapAfterLongSearchIsNotAnotherApp() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(send))))
        p.see(screen(attach), 7); p.see(null, 2)
        assertNotEquals(Show.OtherApp, p.show)
    }
    @Test fun tapWithOnlyANameLeft() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        assertFalse(p.onNamedTap(Concept.ATTACH)) // nothing was shown yet
        p.see(screen(attach)); assertFalse(p.onNamedTap(Concept.CAMERA)); assertTrue(p.onNamedTap(Concept.ATTACH))
        assertEquals(1, p.index)
    }
    @Test fun joinsThePersonWhoWentAhead() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), choose, button(send))))
        p.see(screen(attach)); p.onTouch(); p.see(screen(node(list = true)), 6)
        assertEquals(Show.AskDone, p.show)
        p.see(screen(send), 5); assertEquals(2, p.index); assertEquals(Show.Point(send.box), p.show)
    }
    @Test fun newerVersionIsByNumber() {
        assertTrue(Release.isNewer("0.10", "0.9")); assertTrue(Release.isNewer("1.0", "0.2-prototype")); assertTrue(Release.isNewer("0.2.1", "0.2"))
        assertFalse(Release.isNewer("0.2", "0.2")); assertFalse(Release.isNewer("0.2.0", "0.2")); assertFalse(Release.isNewer("0.1", "0.2"))
    }
    @Test fun updateOnlyFromTheExpectedPlace() {
        val f = "https://github.com/a/b/releases/download/"
        val sum = "sha256:" + "a".repeat(64)
        assertEquals("1.2", Release.of("v1.2", f + "v1.2/x.apk", 10, sum, f)!!.version)
        for (bad in listOf("https://evil.example/x.apk", "http://github.com/a/b/releases/download/v1/x.apk", f + "../../../c/d/x.apk", f + "v1/x.exe", f + "v1/x.apk?y=.apk"))
            assertNull(bad, Release.of("v1.2", bad, 10, sum, f))
        assertNull(Release.of("latest", f + "x.apk", 10, sum, f)); assertNull(Release.of("v1", f + "x.apk", 0, sum, f))
        assertNull(Release.of("v1", f + "x.apk", Release.MAX_SIZE + 1, sum, f)); assertNull(Release.of("v1", f + "x.apk", 10, "sha256:zz", f))
    }
    @Test fun lastStepIsNeverGuessedAsDone() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(send))))
        p.see(screen(send)); p.onTouch(); p.see(screen(attach), 12)
        assertEquals(Show.AskDone, p.show)
        p.notDone(); p.see(screen(attach), 12); assertEquals(Show.NotFound, p.show)
        p.see(screen(send)); p.onTouch(); p.see(screen(attach), 12)
        p.saidDone(); assertEquals(Show.Finished, p.show)
    }
    @Test fun missedTapIsNoticedButScrollingIsNot() {
        val row = node(list = true)
        assertTrue(screenChanged(screen(row, attach), screen(send)))
        assertFalse(screenChanged(screen(row, attach), screen(row.copy(box = Box(0, 0, 9, 9)), row, attach)))
        assertFalse(screenChanged(screen(row), screen(row, row)))
    }
    @Test fun previousAndSaidDone() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.previous(); assertEquals(0, p.index)
        p.saidDone(); assertEquals(1, p.index)
        p.previous(); assertEquals(0, p.index)
        p.saidDone(); p.saidDone(); assertEquals(Show.Finished, p.show)
    }

    // --- found in review ---
    @Test fun paymentIsPrivate() {
        for (c in listOf("com.whatsapp.payments.ui.IndiaUpiSendPaymentActivity", "com.whatsapp.IndiaUpiPin")) assertTrue(c, Private.screen(c))
        for (c in listOf("com.whatsapp.Conversation", "com.whatsapp.HomeActivity", "")) assertFalse(c, Private.screen(c))
        val pay = node("pickfiletype_payment_holder")
        assertNull(StepMaker.clues(screen(pay), pay))
        val c = clues(send).copy(viewId = "pickfiletype_payment_holder")
        assertEquals(Match.None, Matcher.find(c.copy(concept = null), screen(pay)))
        val file = java.io.ByteArrayOutputStream().also { o -> java.io.DataOutputStream(o).run {
            writeInt(0x4157415A); writeByte(2); writeByte(1); writeUTF("WA_PHOTO"); writeByte(1); writeByte(0); writeUTF("upi_pay"); writeUTF(""); writeUTF(""); writeByte(0)
            writeFloat(0f); writeFloat(0f); writeInt(0); writeInt(0) } }.toByteArray()
        refuses(file)
        GuideFile.read(String(file, Charsets.ISO_8859_1).replace("upi_pay", "add_pay").toByteArray(Charsets.ISO_8859_1)) // only the name was wrong
    }
    @Test fun placeAloneNeverDecides() {
        val far = node(null, Concept.SEND, Box(0, 100, 100, 200), cls = "x", path = listOf(9))
        val c = clues(node(null, Concept.SEND))
        assertEquals(Match.Unsure, Matcher.find(c, screen(node(null, Concept.SEND), far)))
    }
    @Test fun buttonInsideItsFrameIsOneButton() {
        val inner = node(null, Concept.SEND, Box(910, 2210, 990, 2290))
        assertEquals(inner, found(Matcher.find(clues(node(null, Concept.SEND)), screen(node(null, Concept.SEND), inner))))
    }
    @Test fun phoneQuestionIsNotAnotherApp() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.see(screen(attach))
        p.see(Screen("com.android.permissioncontroller", false, 1, 1, emptyList(), phoneAsks = true), 20)
        assertEquals(Show.PhoneAsks, p.show)
        p.see(screen(node("other")), 1)
        assertEquals(Show.Searching, p.show)
        p.see(screen(attach))
        assertTrue(p.show is Show.Point); assertEquals(0, p.index)
    }
    @Test fun nextButtonThatWasAlwaysThereProvesNothing() {
        val p = Player(Guide(Lesson.WA_PHOTO, listOf(button(attach), button(send))))
        p.see(screen(attach, send)); p.onTouch(); p.see(screen(send), 8)
        assertEquals(0, p.index); assertEquals(Show.AskDone, p.show)
    }
    @Test fun aFullGuideFitsInTheFile() {
        val v = voice + ByteArray(GuideFile.MAX_VOICE - voice.size)
        assertEquals(20, GuideFile.read(GuideFile.write(Guide(Lesson.WA_PHOTO, List(20) { Step(Kind.CHOOSE, null, v, 0) }))).single().steps.size)
    }

    // --- the whole phone ---
    @Test fun aTabThatIsOpenAlreadyIsSkipped() {
        val tab = node("tab_alarm", Concept.ALARM); val add = node("add", Concept.ADD_ALARM, Box(400, 1800, 600, 2000))
        val p = Player(Guide(Lesson.ALARM, listOf(button(tab), button(add))))
        val s = screen(tab.copy(clickable = false, open = true), add)
        for (i in 0..5) p.onScreen(s, i * 400L)
        assertEquals(1, p.index)
        assertEquals(Show.Point(add.box), p.show)
        val q = Player(Guide(Lesson.ALARM, listOf(button(tab), button(add)))) // a closed tab still has to be pressed
        for (i in 0..5) q.onScreen(screen(tab, add), i * 400L)
        assertEquals(0, q.index)
    }
    @Test fun aLastTabThatIsOpenAlreadyIsStillShown() {
        val tab = node("tab_calls", Concept.RECENTS)
        val p = Player(Guide(Lesson.MISSED, listOf(button(tab))))
        val s = screen(tab.copy(clickable = false, open = true))
        for (i in 0..20) p.onScreen(s, i * 400L)
        assertEquals(Show.Point(tab.box), p.show)
        p.onTouch(); p.onScreen(s, 9000)
        assertEquals(Show.Finished, p.show)
    }
    @Test fun scrollingIsNotANewPage() {
        val row = node(null, Concept.SOUND, Box(0, 900, 1080, 1100), list = true); val tab = node("tab_alarm", Concept.ALARM)
        val moved = row.copy(box = Box(0, 500, 1080, 700))
        assertTrue(onlyScrolled(screen(row, tab), screen(moved, tab)))
        assertFalse(onlyScrolled(screen(row, tab), screen(moved, tab.copy(open = true)))) // another tab was pressed
        assertFalse(onlyScrolled(screen(row, tab), screen(moved)))
    }
    @Test fun everyTopicHasLessonsInOrder() {
        for (t in Topic.entries) assertTrue(t.name, t.lessons.size >= 2 && t.lessons.last().name.endsWith("MORE"))
        assertEquals(Lesson.entries.toList(), Topic.entries.flatMap { it.lessons }) // the translated lists follow this order
    }
    @Test fun severalGuidesInOneFile() {
        val all = listOf(Lesson.CALL, Lesson.WIFI).map { Guide(it, listOf(button(send), choose)) }
        assertEquals(listOf(Lesson.CALL, Lesson.WIFI), GuideFile.read(GuideFile.write(all)).map { it.lesson })
        try { GuideFile.write(all + all); fail("same lesson twice") } catch (_: IOException) {}
        try { GuideFile.write(emptyList()); fail("empty") } catch (_: IOException) {}
    }
    @Test fun numbersAreNeverKept() {
        val seven = node("seven", Concept.CALL).copy(digit = true)
        assertNull(StepMaker.clues(screen(seven), seven))
        assertFalse(Matcher.fits(clues(node("seven")), seven))
    }
    @Test fun keysOfADialPad() {
        for (s in listOf("7", "2 ABC", "07:00", "\u200F7", "*", "\u200E#")) assertTrue(s, Keys.label(s))
        for (s in listOf("", "\u200F", "Call", "Send 5 photos")) assertFalse(s, Keys.label(s))
        for (s in listOf("seven", "digit_7", "key_5", "keypad_9", "btn_zero", "num3", "dialpad_key_number_1")) assertTrue(s, Keys.id(s))
        for (s in listOf(null, "send", "call_button", "dialpad_floating_action_button", "phone", "someone", "tab_2", "done")) assertFalse(s, Keys.id(s))
    }
    @Test fun pressingTheNextButtonEndsTheirOwnPart() {
        val call = node("dial_button", Concept.CALL)
        val seven = node(null, null, Box(100, 100, 200, 200)).copy(digit = true, inList = true)
        val s = screen(call, seven)
        val p = Player(Guide(Lesson.DIAL, listOf(choose, button(call), choose)))
        p.onScreen(s, 0); p.onScreen(s, 400)
        assertFalse(p.onTap(seven)); assertEquals(0, p.index)
        assertTrue(p.onTap(call)); assertEquals(2, p.index)
        val q = Player(Guide(Lesson.DIAL, listOf(choose, button(call))))
        q.onScreen(s, 0)
        assertTrue(q.onTap(call)); assertEquals(Show.Finished, q.show)
    }
    @Test fun aFileFromANewerAppSaysSo() {
        val f = GuideFile.write(Guide(Lesson.CALL, listOf(choose)))
        try { GuideFile.read(f.copyOf().also { it[4] = 3 }); fail() } catch (_: NewerGuide) {}
        try { GuideFile.read(f.copyOf().also { it[4] = 1 }); fail() } catch (e: IOException) { assertFalse(e is NewerGuide) }
    }
    @Test fun settingsRowsAreButtons() {
        val row = node(null, Concept.NETWORK, list = true)
        assertEquals(Concept.NETWORK, StepMaker.clues(screen(row), row)!!.concept)
        for (s in listOf("Wi-Fi", "وائی فائی", "वाई-फ़ाई", "واي فاي")) assertEquals(s, Concept.WIFI, Concept.of(s))
    }
}
