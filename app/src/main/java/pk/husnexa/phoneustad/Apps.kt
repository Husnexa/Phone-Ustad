package pk.husnexa.phoneustad

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.*
import pk.husnexa.phoneustad.core.Topic

/** Which apps belong to a topic. A guide works only in those; everything else, banking apps included, is out of reach. */
object Apps {
    private const val STANDIN = "pk.husnexa.phoneustad.standin"

    private fun fixed(t: Topic) = when (t) {
        Topic.WHATSAPP -> listOf("com.whatsapp", "com.whatsapp.w4b") + if (BuildConfig.DEBUG) listOf(STANDIN) else emptyList()
        Topic.YOUTUBE -> listOf("com.google.android.youtube")
        Topic.MAPS -> listOf("com.google.android.apps.maps")
        Topic.INTERNET -> listOf("com.android.chrome", "com.sec.android.app.sbrowser")
        Topic.PHONE -> listOf("com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer")
        Topic.CONTACTS -> listOf("com.google.android.contacts", "com.samsung.android.app.contacts", "com.android.contacts")
        Topic.GALLERY -> listOf("com.google.android.apps.photos", "com.sec.android.gallery3d", "com.miui.gallery", "com.coloros.gallery3d", "com.vivo.gallery", "com.google.android.apps.photosgo", "com.android.gallery3d", "com.oneplus.gallery", "com.gallery20", "com.huawei.photos")
        Topic.CLOCK -> listOf("com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock", "com.coloros.alarmclock", "com.oneplus.deskclock", "com.android.BBKClock", "com.huawei.deskclock")
        Topic.CALCULATOR -> listOf("com.google.android.calculator", "com.sec.android.app.popupcalculator", "com.miui.calculator", "com.android.calculator2", "com.coloros.calculator", "com.oneplus.calculator", "com.android.bbkcalculator", "com.transsion.calculator", "com.huawei.calculator")
        Topic.SETTINGS -> listOf("com.android.settings")
        Topic.CAMERA -> listOf("com.sec.android.app.camera", "com.google.android.GoogleCamera", "com.android.camera", "com.android.camera2", "com.oppo.camera", "com.oneplus.camera", "com.transsion.camera", "com.huawei.camera")
        Topic.SMS -> listOf("com.google.android.apps.messaging", "com.samsung.android.messaging", "com.android.mms")
    }

    /** Each phone brand has its own phone, camera and gallery app. This asks Android for the one in use. */
    private fun question(t: Topic): Intent? = when (t) {
        Topic.PHONE -> Intent(Intent.ACTION_DIAL)
        Topic.CONTACTS -> Intent(Intent.ACTION_VIEW, ContactsContract.Contacts.CONTENT_URI)
        Topic.SMS -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
        Topic.CAMERA -> Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        Topic.GALLERY -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_GALLERY)
        Topic.CLOCK -> Intent(AlarmClock.ACTION_SHOW_ALARMS)
        Topic.CALCULATOR -> Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_CALCULATOR)
        Topic.SETTINGS -> Intent(Settings.ACTION_SETTINGS)
        else -> null
    }

    private fun installed(c: Context, pkg: String) = try { c.packageManager.getApplicationInfo(pkg, 0).enabled } catch (_: Exception) { false }

    /** The app that will be opened, or null when the phone has none. */
    fun main(c: Context, t: Topic): String? {
        // "android" and the like mean that several apps could answer; then the known ones decide.
        val sms = if (t == Topic.SMS) Telephony.Sms.getDefaultSmsPackage(c) else null // WhatsApp can answer the question too
        val own = sms ?: question(t)?.resolveActivity(c.packageManager)?.packageName?.takeIf { it != "android" && !it.contains("resolver") }
        return (listOfNotNull(own) + fixed(t)).firstOrNull { installed(c, it) }
    }

    /** Calls and contacts, and camera and photos, lead into each other. */
    fun allowed(c: Context, t: Topic): Set<String> {
        val also = when (t) {
            Topic.PHONE -> listOf(Topic.CONTACTS); Topic.CONTACTS -> listOf(Topic.PHONE)
            Topic.CAMERA -> listOf(Topic.GALLERY); Topic.GALLERY -> listOf(Topic.CAMERA)
            else -> emptyList()
        }
        val calls = if (t == Topic.PHONE || t == Topic.CONTACTS) listOf("com.samsung.android.incallui", "com.android.incallui") else emptyList()
        return (listOf(t) + also).flatMap { fixed(it) + listOfNotNull(main(c, it)) }.toSet() + calls
    }

    /** Opens the app. [fresh]: at its first screen, so teaching and learning start from the same place. */
    fun open(c: Context, t: Topic, fresh: Boolean = true): Boolean {
        val pkg = main(c, t) ?: return false
        // On some phones calls and contacts are one app; its icon does not say which of the two opens.
        val shared = t == Topic.PHONE && pkg == main(c, Topic.CONTACTS) || t == Topic.CONTACTS && pkg == main(c, Topic.PHONE)
        val i = (if (shared) null else c.packageManager.getLaunchIntentForPackage(pkg)) ?: question(t)?.setPackage(pkg) ?: return false
        return try {
            c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or if (fresh) Intent.FLAG_ACTIVITY_CLEAR_TASK else 0)); true
        } catch (_: Exception) { false }
    }

    fun version(c: Context, t: Topic) = main(c, t)?.let { p -> try { "$p ${c.packageManager.getPackageInfo(p, 0).versionName}" } catch (_: Exception) { p } } ?: "✗"
}
