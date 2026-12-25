package pk.husnexa.phoneustad

import android.app.*
import android.app.job.*
import android.content.*
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import org.json.JSONObject
import pk.husnexa.phoneustad.core.Release
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlin.concurrent.thread

/**
 * The only code that uses the internet. It asks GitHub for the newest version and downloads its APK when the
 * person presses the button. Nothing about the person, the phone or the guides is sent.
 */
object Updater {
    enum class State { IDLE, CHECKING, LATEST, DOWNLOADING, INSTALLING, OFFLINE, BUSY, BAD, STOPPED }

    @Volatile var state = State.IDLE; private set
    @Volatile var percent = 0; private set
    @Volatile var session = -1; private set
    var onChange: (() -> Unit)? = null
    private val ui = Handler(Looper.getMainLooper())

    fun set(s: State) { state = s; redraw() }
    fun redraw() { ui.post { onChange?.invoke() } }

    private fun prefs(c: Context) = c.getSharedPreferences("update", Context.MODE_PRIVATE)
    private class Busy : IOException()
    private fun busy() = state == State.CHECKING || state == State.DOWNLOADING

    /** The update found earlier, if this phone does not have it yet. */
    fun waiting(c: Context): Release? {
        val p = prefs(c)
        val r = Release.of(p.getString("tag", "")!!, p.getString("url", "")!!, p.getLong("size", 0), p.getString("sha", null), BuildConfig.UPDATE_FILES)
        return r?.takeIf { Release.isNewer(it.version, BuildConfig.VERSION_NAME) }
    }

    /** When the app is opened: at most once in six hours, and without a word if there is no internet. */
    fun checkQuietly(c: Context) {
        val p = prefs(c)
        val since = System.currentTimeMillis() - p.getLong("checked", 0)
        if (busy() || since in 0..6 * 3600_000L) return
        thread { try { fetch(c) } catch (e: Exception) { Log.i(TAG, "quiet check failed: ${e.javaClass.simpleName}") }; ui.post { onChange?.invoke() } }
    }

    fun check(c: Context) {
        if (busy()) return
        set(State.CHECKING)
        thread { set(try { fetch(c); if (waiting(c) == null) State.LATEST else State.IDLE } catch (_: Busy) { State.BUSY } catch (_: Exception) { State.OFFLINE }) }
    }

    /** Runs on a background thread. */
    fun fetch(c: Context) {
        val h = open(BuildConfig.UPDATE_API)
        try {
            val e = prefs(c).edit().remove("tag").remove("url").remove("size").remove("sha")
            if (h.responseCode == 200) {
                val j = JSONObject(String(h.inputStream.use { read(it, 500_000) }))
                val files = j.getJSONArray("assets")
                val apk = (0 until files.length()).map { files.getJSONObject(it) }.firstOrNull { it.getString("name").endsWith(".apk") }
                if (apk != null) e.putString("tag", j.getString("tag_name")).putString("url", apk.getString("browser_download_url"))
                    .putLong("size", apk.getLong("size")).putString("sha", apk.optString("digest").takeIf { it.startsWith("sha256:") })
            } else if (h.responseCode == 403 || h.responseCode == 429) {
                // Too many phones behind one address asked just now. Try again in an hour, not at every start.
                prefs(c).edit().putLong("checked", System.currentTimeMillis() - 5 * 3600_000L).apply()
                throw Busy()
            } else if (h.responseCode != 404) throw IOException("answer ${h.responseCode}") // 404: nothing published yet
            e.putLong("checked", System.currentTimeMillis()).apply()
        } finally { h.disconnect() }
    }

    fun install(c: Context, r: Release) {
        if (busy()) return
        percent = 0
        set(State.DOWNLOADING)
        val app = c.applicationContext
        thread {
            val f = File(app.cacheDir, "update.apk")
            try {
                // Mobile internet often drops in the middle, so try three times.
                for (n in 1..3) try { percent = 0; download(r, f); break }
                catch (e: IOException) { if (n == 3) throw e; Log.i(TAG, "try $n: $e"); Thread.sleep(1500L * n) }
            } catch (e: Exception) { Log.i(TAG, "download failed: $e"); f.delete(); set(if (e is SecurityException) State.BAD else State.OFFLINE); return@thread }
            try {
                if (!trusted(app, f)) { set(State.BAD); return@thread }
                set(State.INSTALLING)
                hand(app, f)
            } catch (e: Exception) { Log.i(TAG, "install failed: $e"); set(State.STOPPED) } finally { f.delete() }
        }
    }

    private fun download(r: Release, to: File) {
        val sum = MessageDigest.getInstance("SHA-256")
        val h = open(r.url)
        try {
            if (h.responseCode != 200) throw IOException("answer ${h.responseCode}")
            h.inputStream.use { s -> to.outputStream().use { o ->
                val part = ByteArray(64 * 1024); var all = 0L
                while (true) {
                    val n = s.read(part); if (n < 0) break
                    all += n; if (all > r.size) throw SecurityException("too long")
                    o.write(part, 0, n); sum.update(part, 0, n)
                    val now = (all * 100 / r.size).toInt()
                    if (now >= percent + 5) { percent = now; set(State.DOWNLOADING) }
                }
                if (all != r.size) throw IOException("cut short")
            } }
        } finally { h.disconnect() }
        val hex = sum.digest().joinToString("") { "%02x".format(it) }
        if (r.sha256 != null && r.sha256 != hex) throw SecurityException("wrong sum")
    }

    /** Same app, newer, and signed with the same key as the one installed. */
    private fun trusted(c: Context, f: File): Boolean {
        val pm = c.packageManager
        @Suppress("DEPRECATION") val flag = if (NEW_KEYS) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val new = pm.getPackageArchiveInfo(f.path, flag) ?: return false
        val old = pm.getPackageInfo(c.packageName, flag)
        val ok = new.packageName == c.packageName && code(new) > code(old) && keys(new).isNotEmpty() && keys(new) == keys(old)
        Log.i(TAG, "file ok=$ok code=${code(old)}->${code(new)}")
        return ok
    }
    @Suppress("DEPRECATION")
    private fun code(p: PackageInfo) = if (Build.VERSION.SDK_INT >= 28) p.longVersionCode else p.versionCode.toLong()
    @Suppress("DEPRECATION")
    private fun keys(p: PackageInfo): Set<String> =
        (if (NEW_KEYS) p.signingInfo?.apkContentsSigners else p.signatures).orEmpty().map { it.toCharsString() }.toSet()

    /** Gives the file to Android, which shows its own question before it installs. */
    private fun hand(c: Context, f: File) {
        val pi = c.packageManager.packageInstaller
        val want = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply { setAppPackageName(c.packageName); setSize(f.length()) }
        // Left over from an earlier try that was not answered.
        for (old in pi.mySessions) try { pi.abandonSession(old.sessionId) } catch (_: Exception) {}
        session = pi.createSession(want)
        pi.openSession(session).use { s ->
            s.openWrite("app", 0, f.length()).use { o -> f.inputStream().use { it.copyTo(o) }; s.fsync(o) }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            s.commit(PendingIntent.getBroadcast(c, 0, Intent(c, InstallReceiver::class.java), flags).intentSender)
        }
    }

    private fun open(url: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        connectTimeout = 15_000; readTimeout = 20_000
        setRequestProperty("User-Agent", "PhoneUstad")
        setRequestProperty("Accept", if (url == BuildConfig.UPDATE_API) "application/vnd.github+json" else "application/octet-stream")
    }

    private fun read(s: InputStream, max: Int): ByteArray {
        val all = ByteArrayOutputStream(); val part = ByteArray(16 * 1024)
        while (true) { val n = s.read(part); if (n < 0) return all.toByteArray(); all.write(part, 0, n); if (all.size() > max) throw IOException("too long") }
    }

    // ---------------------------------------------------------------- news

    /** Looks once a day, also when the app is closed. */
    fun schedule(c: Context) {
        val js = c.getSystemService(JobScheduler::class.java)
        if (js.getPendingJob(JOB) != null) return
        js.schedule(JobInfo.Builder(JOB, ComponentName(c, UpdateJob::class.java)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
            .setPeriodic(24 * 3600_000L).setPersisted(true).build())
    }

    /** One notice per version. It drops in at the top of the screen. */
    fun tell(c: Context) {
        val r = waiting(c) ?: return
        val nm = c.getSystemService(NotificationManager::class.java)
        if (prefs(c).getString("told", null) == r.version || !nm.areNotificationsEnabled()) return
        show(c, say(c, R.string.up_head), say(c, R.string.ver_here, r.version), "update")
        prefs(c).edit().putString("told", r.version).apply()
    }

    /** Android closes the app to replace it, so without this it would seem to have vanished. */
    fun tellUpdated(c: Context) = show(c, say(c, R.string.updated), "", "home")

    /** Recording ended by itself while the person was elsewhere. */
    fun tellStopped(c: Context, l: pk.husnexa.phoneustad.core.Lesson) = show(c, say(c, R.string.rec_stopped), "", "mine", l.name)

    private fun show(c: Context, title: String, text: String, page: String, lesson: String? = null) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("news", say(c, R.string.up_head), NotificationManager.IMPORTANCE_HIGH))
        val tap = PendingIntent.getActivity(c, 1, Intent(c, MainActivity::class.java).putExtra(MainActivity.PAGE, page).putExtra(MainActivity.LESSON, lesson), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(NOTE, Notification.Builder(c, "news").setSmallIcon(R.drawable.ic_fg).setAutoCancel(true).setContentIntent(tap)
            .setContentTitle("Phone Ustad: $title").setContentText(text).build())
    }

    private fun say(c: Context, id: Int, vararg a: Any) = Lang.of(c).getString(id, *a)

    fun hideNews(c: Context) = c.getSystemService(NotificationManager::class.java).cancel(NOTE)

    const val TAG = "PhoneUstadUpdate"
    /** Some older versions know the newer way but return nothing for a file that is not installed. */
    private val NEW_KEYS = Build.VERSION.SDK_INT >= 31
    private const val JOB = 7
    private const val NOTE = 2
}

class UpdateJob : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread {
            val again = try { Updater.fetch(this); Updater.tell(this); Updater.redraw(); false } catch (_: Exception) { true }
            jobFinished(p, again)
        }
        return true
    }
    override fun onStopJob(p: JobParameters) = true
}

class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) { if (i.action == Intent.ACTION_MY_PACKAGE_REPLACED) Updater.tellUpdated(c) }
}

/** Android's answers about the installation. Not exported, so no other app can send a false one. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1) != Updater.session) return
        when (val s = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> @Suppress("DEPRECATION") i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                // An unanswered question from an earlier try may still be open. It must not come up instead of this one.
                ?.let { c.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
            PackageInstaller.STATUS_SUCCESS -> Updater.set(Updater.State.LATEST)
            else -> { Log.i(Updater.TAG, "install answer $s"); Updater.set(Updater.State.STOPPED) }
        }
    }
}
