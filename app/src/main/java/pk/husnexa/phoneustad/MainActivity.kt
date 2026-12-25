package pk.husnexa.phoneustad

import android.Manifest.permission.POST_NOTIFICATIONS
import android.Manifest.permission.RECORD_AUDIO
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View.*
import android.view.WindowInsets
import android.widget.*
import pk.husnexa.phoneustad.core.*
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var col: LinearLayout
    private lateinit var speaker: VoicePlayer
    private var page = "home"
    private var topic = Topic.PHONE
    private var lesson = Lesson.CALL

    override fun attachBaseContext(c: Context) {
        super.attachBaseContext(c)
        Lang.changes(c)?.let { applyOverrideConfiguration(it) }
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        speaker = VoicePlayer(this)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(px(20), px(16), px(20), px(32)) }
        val scroll = ScrollView(this).apply { addView(col); clipToPadding = false }
        scroll.setOnApplyWindowInsetsListener { v, i ->
            if (Build.VERSION.SDK_INT >= 30) i.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()).let { v.setPadding(it.left, it.top, it.right, it.bottom) }
            else @Suppress("DEPRECATION") v.setPadding(i.systemWindowInsetLeft, i.systemWindowInsetTop, i.systemWindowInsetRight, i.systemWindowInsetBottom)
            i
        }
        setContentView(scroll)
        if (!Lang.wasAsked(this)) page = "lang"
        // Opened from the list of recent apps, an old file link is no longer readable.
        if (b == null) { if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) handle(intent) } else { b.getString(PAGE)?.let { page = it }; pick(b.getString(LESSON)) }
        Updater.schedule(this)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); handle(i) }
    override fun onSaveInstanceState(b: Bundle) {
        super.onSaveInstanceState(b)
        if (page != "opening") b.putString(PAGE, page)
        b.putString(LESSON, if (lesson.topic == topic) lesson.name else topic.lessons[0].name)
    }
    override fun onResume() {
        super.onResume()
        PanelService.stop(); RecordService.stop()
        draw()
        Updater.onChange = { if (page in setOf("home", "settings", "update")) draw() }
        Updater.checkQuietly(applicationContext)
    }
    override fun onPause() { super.onPause(); speaker.stop(); Updater.onChange = null }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (page == "home") @Suppress("DEPRECATION") super.onBackPressed() else go(up())
    }

    /** One page back: from a lesson to its part of the phone, from there to the list of parts. */
    private fun up() = when (page) {
        "allowLearn" -> "start"; "start" -> "learnTopic"; "learnTopic" -> "learn"
        "mine", "empty", "allow" -> "teachTopic"; "teachTopic" -> "teach"
        else -> "home"
    }

    private fun go(p: String) { page = p; draw(); (col.parent as ScrollView).scrollTo(0, 0) }
    private fun pick(name: String?) { Lesson.entries.find { it.name == name }?.let { lesson = it; topic = it.topic } }
    private fun backButton() = second(R.string.back) { go(up()) }

    private fun handle(i: Intent) {
        // Anyone can start this screen, so what comes with the start may be broken.
        try { i.getStringExtra(LESSON) to i.getStringExtra(PAGE) } catch (_: RuntimeException) { null }?.let { (l, p) ->
            pick(l)
            when (p) { "mine", "empty", "home", "update" -> page = p; "learn" -> page = "learnTopic" }
        }
        val uri: Uri? = when (i.action) {
            Intent.ACTION_VIEW -> i.data
            Intent.ACTION_SEND -> try { @Suppress("DEPRECATION") i.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM) as? Uri } catch (_: RuntimeException) { null }
            else -> null
        }
        if (uri != null) open(uri)
    }

    private fun open(uri: Uri) {
        page = "opening"; draw()
        thread {
            var newer = false
            val g = try {
                require(uri.scheme == "content")
                contentResolver.openInputStream(uri)!!.use { s ->
                    val buf = java.io.ByteArrayOutputStream()
                    val part = ByteArray(64 * 1024)
                    while (true) { val n = s.read(part); if (n < 0) break; buf.write(part, 0, n); require(buf.size() <= GuideFile.MAX_FILE) }
                    GuideFile.read(buf.toByteArray())
                }
            } catch (e: Exception) { newer = e is NewerGuide; null } catch (_: OutOfMemoryError) { null }
            val ok = g != null && Store.save(applicationContext, Store.OPENED, g)
            runOnUiThread { go(if (ok) "opened" else if (newer) "newer" else "bad") }
        }
    }

    // ---------------------------------------------------------------- pages

    private fun draw() {
        col.removeAllViews()
        when (page) {
            "learn" -> learn()
            "learnTopic" -> learnTopic()
            "start" -> start()
            "opened" -> opened()
            "teach" -> teach()
            "teachTopic" -> teachTopic()
            "mine" -> mine()
            "allowLearn" -> if (Settings.canDrawOverlays(this)) { page = "start"; draw() } else { setup(); backButton() }
            "allow" -> if (Settings.canDrawOverlays(this)) { page = if (Store.has(this, Store.MINE, lesson)) "mine" else "teachTopic"; draw() } else { setup(); backButton() }
            "opening" -> { text(R.string.wait, 22f); backButton() }
            "bad" -> { title(R.string.bad_title); text(R.string.bad); backButton() }
            "newer" -> { title(R.string.bad_title); text(R.string.newer); main(R.string.update) { go("update"); if (Updater.waiting(this) == null) Updater.check(applicationContext) }; backButton() }
            "empty" -> { title(R.string.empty_title); text(getString(R.string.rec_go, 1)); main(R.string.newguide) { newGuide() }; backButton() }
            "settings" -> settings()
            "update" -> update()
            "lang" -> language()
            else -> home()
        }
    }

    private fun home() {
        Updater.hideNews(this)
        if (Updater.waiting(this) != null) { head(R.string.up_head); main(R.string.up_see) { go("update") } }
        title("Phone Ustad")
        text(R.string.intro)
        languageButton()
        if (getSharedPreferences("look", MODE_PRIVATE).getBoolean(LEARNED, false)) askNews()
        // Up to 0.9 the app could see the screen. Android keeps the name of that permission after an update until the app is stopped once.
        if (Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)?.contains(packageName) == true) {
            text(R.string.old_perm)
            second(R.string.appset) { appSettings() }
        }

        add(button(getString(R.string.learn), true, R.drawable.b_sound) { go("learn") })
        head(R.string.own_head)
        text(R.string.own_info)
        add(button(getString(R.string.teach), false, R.drawable.b_mic) { go("teach") })
        text("", 4f)
        second(R.string.settings) { go("settings") }
        maker(28)
    }

    // ------------------------------------------------ learning: a part of the phone, then what to do in it

    private fun learn() {
        title(R.string.pick_learn)
        for (t in Topic.entries) add(button(Lang.topic(this, t), false, Pictures.of(t)) { topic = t; go("learnTopic") })
        head(R.string.file_head)
        second(R.string.openfile) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*"), PICK)
            } catch (_: Exception) { toast(R.string.cant_open) }
        }
        backButton()
    }

    private fun learnTopic() {
        title(Lang.topic(this, topic))
        for (l in topic.lessons.filter { Store.canLearn(this, it) }) add(button(Lang.lesson(this, l), false, Pictures.of(l)) { lesson = l; go("start") })
        backButton()
    }

    private fun start() {
        val steps = Ready.of(lesson)
        val family = Store.family(this, lesson)
        if (steps == null && family == null) return learnTopic()
        title(Lang.lesson(this, lesson))
        val may = Settings.canDrawOverlays(this)
        // Over the settings there is no box, so there the steps are to be read first.
        if (topic == Topic.SETTINGS) text(getString(R.string.set_info), 21f)
        if (steps != null) main(R.string.start) { if (may) play(null) else go("allowLearn") }
        if (family != null) add(button(getString(R.string.fam_btn), true, R.drawable.b_family) { if (may) play(family) else go("allowLearn") })
        if (topic != Topic.SETTINGS) text(getString(R.string.got_info, steps?.size ?: Store.load(this, family!!, lesson)!!.steps.size), 21f, top = 16)
        steps?.forEachIndexed { i, s -> text("${i + 1}. " + Speech.text(this, s.say), 21f, top = 16) }
        if (Store.has(this, Store.RECEIVED, lesson)) second(getString(R.string.fam_btn) + ": " + getString(R.string.remove)) {
            AlertDialog.Builder(this).setMessage(getString(R.string.remove) + ": " + Lang.lesson(this, lesson)).setNegativeButton(R.string.notnow, null)
                .setPositiveButton(R.string.remove) { _, _ -> Store.file(this, Store.RECEIVED, lesson).delete(); go("learnTopic") }.big()
        }
        backButton()
    }

    /** Guides that have just arrived, before they are put with the others. */
    private fun opened() {
        val all = Store.loadAll(this, Store.OPENED)
        if (all.isEmpty()) return home()
        title(R.string.got_title)
        for (g in all) text(Lang.topic(this, g.lesson.topic) + ": " + Lang.lesson(this, g.lesson), 21f)
        text(R.string.known)
        if (all.any { Store.has(this, Store.RECEIVED, it.lesson) }) text(R.string.replace_q)
        main(R.string.ok) {
            val got = Store.accept(this)
            got.firstOrNull()?.let { lesson = it; topic = it.topic }
            go(when (got.size) { 0 -> "bad"; 1 -> "start"; else -> "learn" })
        }
        backButton()
    }

    // ------------------------------------------------ teaching: a family member speaks a lesson

    /** Not the phone's settings: Android lets no box lie over those. */
    private fun teach() {
        title(R.string.pick_teach)
        for (t in Topic.entries) if (t != Topic.SETTINGS) {
            val n = t.lessons.count { Store.has(this, Store.MINE, it) }
            add(button(Lang.topic(this, t) + if (n > 0) "  ✓ $n" else "", false, Pictures.of(t)) { topic = t; go("teachTopic") })
        }
        val mine = Store.lessons(this, Store.MINE)
        if (mine.size > 1) { head(R.string.mine); main(R.string.sendall) { send(mine) } }
        backButton()
    }

    private fun teachTopic() {
        title(Lang.topic(this, topic))
        for (l in topic.lessons) {
            val made = Store.has(this, Store.MINE, l)
            add(button((if (made) "✓ " else "") + Lang.lesson(this, l), false, Pictures.of(l)) { lesson = l; if (made) go("mine") else newGuide() })
        }
        backButton()
    }

    private fun send(l: List<Lesson>) = ShareProvider.share(this, l.mapNotNull { Store.load(this, Store.MINE, it) })

    /** Also in English, so it can be found by someone who landed in a language they cannot read. */
    private fun languageButton() = second(getString(R.string.lang).let { if (it == "Language") it else "$it · Language" }) { from = page; go("lang") }

    private fun language() {
        title("زبان · Zaban · Language")
        val now = if (Lang.wasAsked(this)) Lang.tag(this) else null
        for ((tag, name) in listOf("" to getString(R.string.auto)) + Lang.all)
            add(button(if (tag == now) "✓ $name" else name, tag == now) { Lang.setTag(this, tag); page = from; recreate() })
    }

    private fun settings() {
        title(R.string.settings)
        languageButton()
        head(R.string.color)
        val now = Lang.look(this)
        for ((k, id) in listOf("auto" to R.string.auto, "light" to R.string.light, "dark" to R.string.dark))
            add(button((if (k == now) "✓ " else "") + getString(id), k == now) { if (k != now) { Lang.setLook(this, k); recreate() } })
        head(getString(R.string.version, BuildConfig.VERSION_NAME))
        maker(4)
        updateState()
        text(R.string.net, 17f)
        second(R.string.back) { go("home") }
    }

    private fun update() {
        title(if (Updater.waiting(this) != null) R.string.up_head else R.string.settings)
        updateState()
        second(R.string.back) { go("home") }
    }

    private fun updateState() {
        val r = Updater.waiting(this)
        when (Updater.state) {
            Updater.State.CHECKING -> return text(R.string.wait)
            Updater.State.DOWNLOADING -> return text(getString(R.string.loading, Updater.percent), 21f, true)
            Updater.State.INSTALLING -> text(getString(R.string.askinst), 21f, true)
            Updater.State.OFFLINE -> text(R.string.offline)
            Updater.State.BUSY -> text(R.string.busy)
            Updater.State.BAD -> text(R.string.bad_up)
            Updater.State.STOPPED -> text(R.string.stopped)
            Updater.State.LATEST -> if (r == null) text(R.string.latest)
            Updater.State.IDLE -> {}
        }
        if (r == null) return second(R.string.check) { Updater.check(applicationContext) }
        text(getString(R.string.ver_here, r.version), 21f)
        main(R.string.update) {
            if (packageManager.canRequestPackageInstalls()) Updater.install(this, r)
            else AlertDialog.Builder(this).setMessage(R.string.allow_inst)
                .setNegativeButton(R.string.notnow, null).setPositiveButton(R.string.ok) { _, _ -> launch(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) }.big()
        }
    }

    /** Asked once, and only after a first finished lesson, so the phone may show the news of an update. */
    private fun askNews() {
        val p = getSharedPreferences("look", MODE_PRIVATE)
        if (Build.VERSION.SDK_INT < 33 || p.getBoolean("asked", false) || checkSelfPermission(POST_NOTIFICATIONS) == PERMISSION_GRANTED) return
        p.edit().putBoolean("asked", true).apply()
        requestPermissions(arrayOf(POST_NOTIFICATIONS), NEWS)
    }

    private fun setup() {
        head(R.string.perm_head)
        text(R.string.perm1)
        for (id in listOf(R.string.perm2, R.string.perm3, R.string.perm4, R.string.net)) text("• " + getString(id))
        main(R.string.perm_btn) { launch(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))) }
        text(R.string.perm_find)
        head(R.string.block_head)
        text(R.string.block)
        second(R.string.appset) { appSettings() }
    }
    private fun appSettings() = launch(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))

    private fun mine() {
        val g = Store.load(this, Store.MINE, lesson) ?: return teachTopic()
        title(Lang.lesson(this, lesson))
        text(R.string.mine_info)
        g.steps.forEachIndexed { i, s ->
            val name = getString(R.string.count, i + 1, g.steps.size)
            head(name)
            if (s.sound.isEmpty()) text(R.string.novoice)
            val row = LinearLayout(this)
            if (s.sound.isNotEmpty()) row.addView(button(getString(R.string.listen), false) { speaker.play(s) }.apply { keepWords(halfWidth()) }, half())
            if (g.steps.size > 1) row.addView(button(getString(R.string.remove), false) {
                AlertDialog.Builder(this).setMessage(name).setNegativeButton(R.string.notnow, null)
                    .setPositiveButton(R.string.remove) { _, _ -> speaker.stop(); Store.save(this, Store.MINE, Guide(lesson, g.steps.filterIndexed { n, _ -> n != i })); draw() }.big()
            }.apply { keepWords(halfWidth()) }, half())
            col.addView(row)
        }
        text("")
        main(R.string.send) { send(listOf(lesson)) }
        second(R.string.tryit) { play(Store.MINE) }
        second(R.string.rec_again) { AlertDialog.Builder(this).setMessage(R.string.replace_q)
            .setNegativeButton(R.string.notnow, null).setPositiveButton(R.string.ok) { _, _ -> newGuide() }.big() }
        backButton()
    }

    // ---------------------------------------------------------------- actions

    private fun play(slot: String?) {
        if (!Settings.canDrawOverlays(this)) return go("allow")
        if (Apps.main(this, lesson.topic) == null) return toast(R.string.nowa)
        PanelService.start(this, lesson, slot)
        if (!Apps.open(this, lesson)) { PanelService.stop(); toast(R.string.nowa) }
    }

    /** First the box, then the microphone, then what to do. */
    private fun newGuide() {
        if (!Settings.canDrawOverlays(this)) return go("allow")
        val want = mutableListOf(RECORD_AUDIO)
        if (Build.VERSION.SDK_INT >= 33) want += POST_NOTIFICATIONS
        val missing = want.filter { checkSelfPermission(it) != PERMISSION_GRANTED }
        if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) explain() else requestPermissions(missing.toTypedArray(), MIC)
    }

    override fun onRequestPermissionsResult(code: Int, p: Array<out String>, r: IntArray) {
        if (code != MIC) return
        if (checkSelfPermission(RECORD_AUDIO) == PERMISSION_GRANTED) explain()
        else if (shouldShowRequestPermissionRationale(RECORD_AUDIO)) toast(R.string.mic)
        // Android does not ask again, so the way to its settings is needed.
        else AlertDialog.Builder(this).setMessage(R.string.mic).setNegativeButton(R.string.notnow, null)
            .setPositiveButton(R.string.appset) { _, _ -> appSettings() }.big()
    }

    private fun explain() {
        val lines = listOf(getString(R.string.rec_go, 1), getString(R.string.rec_on), getString(R.string.rec_next), getString(R.string.how3), getString(R.string.how_move), getString(R.string.how4)).joinToString("\n\n") { "• $it" }
        AlertDialog.Builder(this).setTitle(Lang.lesson(this, lesson)).setMessage(lines)
            .setNegativeButton(R.string.notnow, null)
            .setPositiveButton(R.string.start) { _, _ -> record() }
            .big()
    }

    private fun record() {
        if (Apps.main(this, lesson.topic) == null) return toast(R.string.nowa)
        RecordService.start(this, lesson)
        if (!Apps.open(this, lesson)) { RecordService.stop(); toast(R.string.nowa) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (code == PICK && result == RESULT_OK) data?.data?.let { open(it) }
    }

    /** Shows the question with the same large letters as the rest of the app. */
    private fun AlertDialog.Builder.big() {
        val d = show()
        d.findViewById<TextView>(android.R.id.message)?.textSize = 20f
        for (b in listOf(AlertDialog.BUTTON_NEGATIVE, AlertDialog.BUTTON_POSITIVE)) d.getButton(b)?.apply { textSize = 20f; isAllCaps = false; minHeight = px(56) }
    }

    private fun launch(i: Intent) { try { startActivity(i) } catch (_: Exception) { toast(R.string.cant_open) } }
    private fun toast(s: Int) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    // ---------------------------------------------------------------- looks

    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun halfWidth() = resources.displayMetrics.widthPixels / 2f - px(28)
    private fun half() = LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(0, px(4), px(8), px(4)) }

    private fun text(s: String, size: Float = 19f, bold: Boolean = false, top: Int = 8) = col.addView(TextView(this).apply {
        text = s; textSize = size; setTextColor(getColor(R.color.ink)); setLineSpacing(0f, 1.15f)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        // A sentence that begins with an English word must still run in the direction of its language.
        val rtl = this@MainActivity.resources.configuration.layoutDirection == LAYOUT_DIRECTION_RTL
        textDirection = if (rtl) TEXT_DIRECTION_RTL else TEXT_DIRECTION_LTR
        keepWords(resources.displayMetrics.widthPixels.toFloat() - px(40))
    }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(top) })

    private fun text(id: Int, size: Float = 19f) = text(getString(id), size)
    /** The maker's name, the same in every language; in the middle at the end of the first page, under the version in settings. */
    private fun maker(top: Int) {
        text("Developed by M. Husnan", 20f, true, top)
        if (page != "settings") (col.getChildAt(col.childCount - 1) as TextView).gravity = android.view.Gravity.CENTER
    }

    private fun title(s: String) { text(s, 32f, true); heading() }
    /** So that a screen reader can jump from part to part. */
    private fun heading() { if (Build.VERSION.SDK_INT >= 28) col.getChildAt(col.childCount - 1).isAccessibilityHeading = true }
    private fun title(id: Int) = title(getString(id))
    private fun head(id: Int) = head(getString(id))
    private fun main(id: Int, a: () -> Unit) = main(getString(id), a)
    private fun second(id: Int, a: () -> Unit) = second(getString(id), a)
    private fun head(s: String) { text(s, 22f, true, 28); heading() }
    private fun main(s: String, a: () -> Unit) = add(button(s, true, a = a))
    private fun second(s: String, a: () -> Unit) = add(button(s, false, a = a))
    private fun add(b: Button) = col.addView(b, LinearLayout.LayoutParams(-1, -2).apply { topMargin = px(12) })

    /** With a picture the words stand beside it, so that a list can be read down one edge. */
    private fun button(s: String, strong: Boolean, picture: Int = 0, a: () -> Unit) = Button(this).apply {
        text = s; textSize = 21f; isAllCaps = false; minHeight = px(64); stateListAnimator = null; setPadding(px(16), px(6), px(16), px(6))
        setTextColor(getColor(if (strong) R.color.on_green else R.color.green))
        val face = GradientDrawable().apply { cornerRadius = px(16).toFloat(); setColor(getColor(if (strong) R.color.green else R.color.card)); setStroke(px(2), getColor(R.color.green)) }
        // Shows under the finger that the button was felt.
        background = RippleDrawable(ColorStateList.valueOf(currentTextColor and 0xFFFFFF or 0x40000000), face, null)
        if (picture != 0) {
            gravity = Gravity.CENTER_VERTICAL or Gravity.START
            textAlignment = TEXT_ALIGNMENT_VIEW_START
            setCompoundDrawablesRelative(getDrawable(picture)!!.mutate().apply { setTint(currentTextColor); setBounds(0, 0, px(32), px(32)) }, null, null, null)
            compoundDrawablePadding = px(16)
        }
        keepWords(resources.displayMetrics.widthPixels.toFloat() - px(if (picture != 0) 88 else 40))
        setOnClickListener { a() }
    }

    companion object {
        const val PAGE = "page"
        const val LEARNED = "learned"
        const val LESSON = "lesson"
        private const val PICK = 1
        private const val MIC = 2
        private const val NEWS = 3
        private var from = "home" // where the language list was opened
    }
}
