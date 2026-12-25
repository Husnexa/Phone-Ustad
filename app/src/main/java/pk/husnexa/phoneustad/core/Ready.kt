package pk.husnexa.phoneustad.core

/** What is said and written at a step of a ready lesson. The words are in the text "steps", in this order. */
enum class Say {
    CONTACTS, PERSON, CALL, RECENTS, MISSED, KEYPAD, NUMBER, ADD_PERSON, WRITE_PERSON, SAVE, SEARCH, WRITE_NAME,
    WA_PERSON, WRITE, SEND, CLIP, WA_GALLERY, PHOTO, HOLD_MIC, WA_CALL, WA_VIDEO, UPDATES, STATUS,
    SMS_OPEN, SMS_NEW, SMS_WHO, SHUTTER, VIDEO, RECORD, STOP, OPEN_PHOTO, SHARE, SHARE_TO, DELETE, DELETE_SURE,
    YT_WRITE, YT_PICK, MIC, YT_SAY, WEB, WEB_PICK, WRITE_PLACE, DIRECTIONS,
    ALARM, PLUS, TIME, OK, TIMER, TIMER_TIME, START, SUM,
    WIFI_ON, TEXT, TEXT_SLIDE, BRIGHT, BRIGHT_SLIDE, SOUND_SLIDE, PAIR, BT_PICK;

    /** This takes a while: the voice must not go on too early. */
    val slow get() = this in setOf(NUMBER, WRITE_PERSON, WRITE_NAME, WRITE, SMS_WHO, YT_WRITE, WEB, WRITE_PLACE, TIME, TIMER_TIME, SUM)

    /** What to press is near the top of the screen, so the words go to the bottom. */
    val low get() = this in setOf(PERSON, MISSED, WRITE_PERSON, WRITE_NAME, WA_PERSON, STATUS, SMS_OPEN, SMS_WHO, OPEN_PHOTO, YT_WRITE, YT_PICK, WEB, WEB_PICK, WRITE_PLACE, WIFI_ON, BRIGHT_SLIDE, SOUND_SLIDE, BT_PICK)
}

/** [maybe]: some phones do not have this step, or are already past it. */
class Step(val say: Say, val maybe: Boolean = false)

/** The lessons. The app only speaks and shows words and a picture; it cannot see the screen and presses nothing. */
object Ready {
    /** Null for "something else": that is only there when a family member made it. */
    fun of(l: Lesson): List<Step>? = all[l]

    private fun maybe(s: Say) = Step(s, true)
    private fun steps(vararg s: Any) = s.map { it as? Step ?: Step(it as Say) }

    private val all: Map<Lesson, List<Step>> = mapOf(
        Lesson.CALL to steps(maybe(Say.CONTACTS), Say.PERSON, Say.CALL),
        Lesson.MISSED to steps(maybe(Say.RECENTS), Say.MISSED),
        Lesson.DIAL to steps(maybe(Say.KEYPAD), Say.NUMBER, Say.CALL),
        Lesson.SAVE_NUMBER to steps(Say.ADD_PERSON, Say.WRITE_PERSON, Say.SAVE),
        Lesson.FIND_NUMBER to steps(Say.SEARCH, Say.WRITE_NAME),
        Lesson.WA_MESSAGE to steps(Say.WA_PERSON, Say.WRITE, Say.SEND),
        Lesson.WA_PHOTO to steps(Say.WA_PERSON, Say.CLIP, Say.WA_GALLERY, Say.PHOTO, Say.SEND),
        Lesson.WA_VOICE to steps(Say.WA_PERSON, Say.HOLD_MIC),
        Lesson.WA_CALL to steps(Say.WA_PERSON, Say.WA_CALL),
        Lesson.WA_VIDEO to steps(Say.WA_PERSON, Say.WA_VIDEO),
        Lesson.WA_STATUS to steps(Say.UPDATES, Say.STATUS),
        Lesson.SMS_READ to steps(Say.SMS_OPEN),
        Lesson.SMS_SEND to steps(Say.SMS_NEW, Say.SMS_WHO, Say.WRITE, Say.SEND),
        Lesson.TAKE_PHOTO to steps(Say.SHUTTER),
        Lesson.TAKE_VIDEO to steps(Say.VIDEO, Say.RECORD, Say.STOP),
        Lesson.SEE_PHOTOS to steps(Say.OPEN_PHOTO),
        Lesson.SHARE_PHOTO to steps(Say.OPEN_PHOTO, Say.SHARE, Say.SHARE_TO),
        Lesson.DELETE_PHOTO to steps(Say.OPEN_PHOTO, Say.DELETE, Say.DELETE_SURE),
        Lesson.YT_SEARCH to steps(Say.SEARCH, Say.YT_WRITE, Say.YT_PICK),
        Lesson.YT_VOICE to steps(Say.SEARCH, Say.MIC, Say.YT_SAY, Say.YT_PICK),
        Lesson.WEB_SEARCH to steps(Say.WEB, Say.WEB_PICK),
        Lesson.FIND_PLACE to steps(Say.WRITE_PLACE, Say.DIRECTIONS),
        Lesson.ALARM to steps(maybe(Say.ALARM), Say.PLUS, Say.TIME, Say.OK),
        Lesson.TIMER to steps(maybe(Say.TIMER), Say.TIMER_TIME, Say.START),
        Lesson.SUM to steps(Say.SUM),
        // The right page of the settings opens by itself: see Apps.page.
        Lesson.WIFI to steps(Say.WIFI_ON),
        Lesson.TEXT_SIZE to steps(Say.TEXT, Say.TEXT_SLIDE),
        Lesson.BRIGHTNESS to steps(maybe(Say.BRIGHT), Say.BRIGHT_SLIDE),
        Lesson.RING_SOUND to steps(Say.SOUND_SLIDE),
        Lesson.BLUETOOTH to steps(maybe(Say.PAIR), Say.BT_PICK),
    )
}
