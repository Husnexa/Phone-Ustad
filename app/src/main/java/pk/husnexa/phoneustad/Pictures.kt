package pk.husnexa.phoneustad

import pk.husnexa.phoneustad.core.*

/** What the button of a step looks like on most phones. The shapes are Google's Material icons (Apache License 2.0). */
object Pictures {
    fun of(t: Topic) = when (t) {
        Topic.PHONE -> R.drawable.b_call
        Topic.CONTACTS -> R.drawable.b_person
        Topic.WHATSAPP -> R.drawable.b_chat
        Topic.SMS -> R.drawable.b_mail
        Topic.CAMERA -> R.drawable.b_camera
        Topic.GALLERY -> R.drawable.b_photo
        Topic.YOUTUBE -> R.drawable.b_play
        Topic.INTERNET -> R.drawable.b_globe
        Topic.MAPS -> R.drawable.b_place
        Topic.CLOCK -> R.drawable.b_alarm
        Topic.CALCULATOR -> R.drawable.b_sum
        Topic.SETTINGS -> R.drawable.b_gear
    }

    /** The picture that tells this lesson from the others of its topic. */
    fun of(l: Lesson): Int = when (l) {
        Lesson.CALL -> R.drawable.b_person
        Lesson.WA_MESSAGE -> R.drawable.b_send
        Lesson.WA_PHOTO -> R.drawable.b_photo
        Lesson.WA_STATUS -> R.drawable.b_round
        Lesson.YT_VOICE -> R.drawable.b_mic
        Lesson.WEB_SEARCH -> R.drawable.b_search
        Lesson.SMS_READ -> R.drawable.b_mail
        Lesson.TAKE_PHOTO -> R.drawable.b_camera
        Lesson.ALARM -> R.drawable.b_alarm
        Lesson.SHARE_PHOTO -> R.drawable.b_share
        else -> Ready.of(l)?.firstNotNullOfOrNull { of(it.say) } ?: if (l.name.endsWith("_MORE")) R.drawable.b_family else of(l.topic)
    }

    fun of(s: Say): Int? = when (s) {
        Say.CONTACTS -> R.drawable.b_person
        Say.CALL, Say.WA_CALL -> R.drawable.b_call
        Say.RECENTS -> R.drawable.b_recent
        Say.KEYPAD -> R.drawable.b_keypad
        Say.ADD_PERSON, Say.PLUS -> R.drawable.b_plus
        Say.SEARCH -> R.drawable.b_search
        Say.SEND -> R.drawable.b_send
        Say.CLIP -> R.drawable.b_clip
        Say.WA_GALLERY -> R.drawable.b_photo
        Say.HOLD_MIC, Say.MIC -> R.drawable.b_mic
        Say.WA_VIDEO, Say.VIDEO -> R.drawable.b_video
        Say.SMS_NEW -> R.drawable.b_chat
        Say.SHUTTER, Say.RECORD -> R.drawable.b_round
        Say.STOP -> R.drawable.b_stop
        Say.SHARE -> R.drawable.b_share
        Say.DELETE -> R.drawable.b_bin
        Say.DIRECTIONS -> R.drawable.b_way
        Say.ALARM -> R.drawable.b_alarm
        Say.TIMER -> R.drawable.b_timer
        Say.START -> R.drawable.b_play
        Say.WIFI_ON -> R.drawable.b_wifi
        Say.TEXT -> R.drawable.b_letters
        Say.BRIGHT, Say.BRIGHT_SLIDE -> R.drawable.b_sun
        Say.SOUND_SLIDE -> R.drawable.b_sound
        Say.PAIR, Say.BT_PICK -> R.drawable.b_bluetooth
        else -> null
    }
}
