package pk.husnexa.phoneustad.core

/** The parts of the phone that can be taught. Bank, payment and shop apps are left out on purpose. Names go into guide files: never rename. */
enum class Topic(val sign: String) {
    PHONE("📞"), CONTACTS("👤"), WHATSAPP("💬"), SMS("✉️"), CAMERA("📷"), GALLERY("🖼️"),
    YOUTUBE("▶️"), INTERNET("🌐"), MAPS("📍"), CLOCK("⏰"), CALCULATOR("🧮"), SETTINGS("⚙️");

    val lessons get() = Lesson.entries.filter { it.topic == this }
}

/** One thing to learn. Its name in each language is in the text "lessons", in this order. */
enum class Lesson(val topic: Topic) {
    CALL(Topic.PHONE), MISSED(Topic.PHONE), DIAL(Topic.PHONE), PHONE_MORE(Topic.PHONE),
    SAVE_NUMBER(Topic.CONTACTS), FIND_NUMBER(Topic.CONTACTS), CONTACTS_MORE(Topic.CONTACTS),
    WA_MESSAGE(Topic.WHATSAPP), WA_PHOTO(Topic.WHATSAPP), WA_VOICE(Topic.WHATSAPP), WA_CALL(Topic.WHATSAPP), WA_VIDEO(Topic.WHATSAPP), WA_STATUS(Topic.WHATSAPP), WA_MORE(Topic.WHATSAPP),
    SMS_READ(Topic.SMS), SMS_SEND(Topic.SMS), SMS_MORE(Topic.SMS),
    TAKE_PHOTO(Topic.CAMERA), TAKE_VIDEO(Topic.CAMERA), CAMERA_MORE(Topic.CAMERA),
    SEE_PHOTOS(Topic.GALLERY), SHARE_PHOTO(Topic.GALLERY), DELETE_PHOTO(Topic.GALLERY), GALLERY_MORE(Topic.GALLERY),
    YT_SEARCH(Topic.YOUTUBE), YT_VOICE(Topic.YOUTUBE), YT_MORE(Topic.YOUTUBE),
    WEB_SEARCH(Topic.INTERNET), WEB_MORE(Topic.INTERNET),
    FIND_PLACE(Topic.MAPS), MAPS_MORE(Topic.MAPS),
    ALARM(Topic.CLOCK), TIMER(Topic.CLOCK), CLOCK_MORE(Topic.CLOCK),
    SUM(Topic.CALCULATOR), CALCULATOR_MORE(Topic.CALCULATOR),
    WIFI(Topic.SETTINGS), TEXT_SIZE(Topic.SETTINGS), BRIGHTNESS(Topic.SETTINGS), RING_SOUND(Topic.SETTINGS), BLUETOOTH(Topic.SETTINGS), SETTINGS_MORE(Topic.SETTINGS),
}
