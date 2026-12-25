package pk.husnexa.phoneustad.core

/**
 * Known button names, in several phone languages. This list is also the privacy wall: a label seen on
 * screen is only ever kept as one of these names. Any other text (a contact, a message) becomes null
 * and is dropped at once, so it can never reach a guide file.
 */
enum class Concept(vararg val labels: String) {
    ATTACH("attach", "attach file", "attachment", "منسلک کریں", "اٹیچ کریں", "संलग्न करें", "अटैच करें", "إرفاق"),
    GALLERY("gallery", "photos & videos", "photos and videos", "photo & video library", "گیلری", "تصاویر اور ویڈیوز", "गैलरी", "गैलेरी", "المعرض"),
    CAMERA("camera", "کیمرہ", "کیمرا", "कैमरा", "الكاميرا"),
    DOCUMENT("document", "دستاویز", "डॉक्यूमेंट", "مستند"),
    LOCATION("location", "مقام", "लोकेशन", "الموقع"),
    CONTACT("contact", "رابطہ", "संपर्क", "جهة اتصال"),
    AUDIO("audio", "آڈیو", "ऑडियो", "الصوت"),
    POLL("poll", "پول", "पोल", "استطلاع رأي"),
    SEND("send", "بھیجیں", "ارسال کریں", "भेजें", "إرسال"),
    VOICE_NOTE("voice message", "صوتی پیغام", "वॉइस मैसेज", "رسالة صوتية"),
    NEW_CHAT("new chat", "send message", "نئی چیٹ", "नई चैट", "دردشة جديدة"),
    SEARCH("search", "تلاش کریں", "खोजें", "بحث", "search here"),
    CHATS("chats", "چیٹس", "चैट", "الدردشات"),
    CALLS("calls", "کالز", "कॉल", "المكالمات"),
    UPDATES("updates", "اپ ڈیٹس", "अपडेट", "المستجدات"),
    NEXT("next", "اگلا", "आगे", "التالي"),
    DONE("done", "ہو گیا", "हो गया", "تم"),
    BACK("back", "navigate up", "واپس", "वापस", "رجوع", "الرجوع للأعلى"),
    MORE("more options", "مزید اختیارات", "अधिक विकल्प", "خيارات إضافية"),
    // From here on the first four labels are English, Urdu, Hindi and Arabic, and are also the shown names.
    CALL("call", "کال کریں", "कॉल करें", "اتصال", "dial"),
    VIDEO_CALL("video call", "ویڈیو کال", "वीडियो कॉल", "مكالمة فيديو"),
    VOICE_CALL("voice call", "صوتی کال", "वॉइस कॉल", "مكالمة صوتية", "audio call"),
    CONTACTS("contacts", "رابطے", "संपर्कों की सूची", "جهات الاتصال", "people"),
    RECENTS("recents", "حالیہ", "हाल ही के", "الأخيرة", "recent calls", "recent", "call history"),
    KEYPAD("keypad", "کی پیڈ", "कीपैड", "لوحة المفاتيح", "dialpad", "dial pad", "key pad", "phone keypad"),
    NEW_CONTACT("create contact", "رابطہ بنائیں", "संपर्क बनाएं", "إنشاء جهة اتصال", "create new contact", "add contact", "new contact", "add new contact"),
    SAVE("save", "محفوظ کریں", "सेव करें", "حفظ"),
    DELETE("delete", "حذف کریں", "मिटाएं", "حذف", "move to trash", "move to bin", "trash", "bin"),
    SHARE("share", "اشتراک کریں", "शेयर करें", "مشاركة"),
    EDIT("edit", "ترمیم کریں", "बदलाव करें", "تعديل"),
    SHUTTER("shutter", "تصویر کھینچیں", "फ़ोटो खींचें", "التقاط صورة", "take photo", "take picture", "take a photo", "shutter button"),
    PHOTO("photo", "تصویر", "फ़ोटो", "صورة"),
    VIDEO("video", "ویڈیو", "वीडियो", "فيديو"),
    RECORD("record", "ریکارڈ کریں", "रिकॉर्ड करें", "تسجيل", "start recording", "start video", "record video"),
    STOP("stop", "روکیں", "रोकें", "إيقاف", "stop recording", "stop video"),
    SWITCH_CAMERA("switch camera", "کیمرہ بدلیں", "कैमरा बदलें", "تبديل الكاميرا", "flip camera", "switch to front camera", "switch to back camera"),
    VOICE_SEARCH("voice search", "صوتی تلاش", "बोलकर खोजें", "البحث الصوتي", "search with your voice", "start voice search"),
    START_CHAT("start chat", "چیٹ شروع کریں", "चैट शुरू करें", "بدء محادثة", "new message", "compose", "start new conversation", "new conversation"),
    DIRECTIONS("directions", "سمتیں", "दिशा निर्देश", "الاتجاهات"),
    ALARM("alarm", "الارم", "अलार्म", "المنبه", "alarms"),
    ADD_ALARM("add alarm", "الارم شامل کریں", "अलार्म जोड़ें", "إضافة منبه", "add", "new alarm"),
    TIMER("timer", "ٹائمر", "टाइमर", "الموقت", "timers"),
    START("start", "شروع کریں", "शुरू करें", "بدء"),
    OK("ok", "ٹھیک ہے", "ठीक है", "حسنًا"),
    CANCEL("cancel", "منسوخ کریں", "रद्द करें", "إلغاء"),
    NETWORK("network & internet", "نیٹ ورک اور انٹرنیٹ", "नेटवर्क और इंटरनेट", "الشبكة والإنترنت", "network and internet", "connections", "connection & sharing"),
    INTERNET("internet", "انٹرنیٹ", "इंटरनेट", "الإنترنت"),
    WIFI("wi-fi", "وائی فائی", "वाई-फ़ाई", "واي فاي", "wifi", "wlan"),
    DEVICES("connected devices", "منسلک آلات", "कनेक्ट किए गए डिवाइस", "الأجهزة المتصلة"),
    BLUETOOTH("bluetooth", "بلوٹوتھ", "ब्लूटूथ", "البلوتوث"),
    DISPLAY("display", "ڈسپلے", "डिसप्ले", "الشاشة", "display & brightness", "display and brightness", "display & touch"),
    BRIGHTNESS("brightness level", "چمک کی سطح", "स्क्रीन की चमक", "مستوى السطوع", "brightness"),
    TEXT_SIZE("font size", "فونٹ سائز", "फ़ॉन्ट का साइज़", "حجم الخط", "text size", "display size and text", "font size and style", "font"),
    SOUND("sound & vibration", "آواز اور ارتعاش", "आवाज़ और वाइब्रेशन", "الصوت والاهتزاز", "sound", "sound and vibration", "sounds and vibration", "sounds & vibration");

    /** For names that are not in the translated list "concepts". */
    fun shown(language: String) = labels[when (language) { "ur", "pa-Arab", "ps", "sd", "skr" -> 1; "hi" -> 2; "ar" -> 3; else -> 0 }]

    companion object {
        private val byLabel = entries.flatMap { c -> c.labels.map { clean(it) to c } }.toMap()

        fun of(label: CharSequence?): Concept? =
            if (label == null || label.length > 40) null else byLabel[clean(label.toString())]

        /** Lower case, single spaces, without invisible direction marks and Arabic vowel marks. */
        private fun clean(s: String) = s.lowercase()
            .replace(Regex("[\\u200B-\\u200F\\u202A-\\u202E\\u2066-\\u2069\\u064B-\\u0652\\u0640]"), "")
            .replace(Regex("\\s+"), " ")
            .trim(' ', '.', ':', '…')
    }
}
