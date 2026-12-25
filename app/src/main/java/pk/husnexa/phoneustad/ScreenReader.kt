package pk.husnexa.phoneustad

import android.accessibilityservice.AccessibilityService
import android.graphics.Rect
import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import pk.husnexa.phoneustad.core.*

/** Turns the live screen into [Screen]. Labels become a known [Concept] or nothing, right here. */
class ScreenReader(private val service: AccessibilityService) {

    /** Full name of the chat app's screen in front, as Android reports it. Only used to notice payments. */
    var front = ""
    private val power by lazy { service.getSystemService(android.os.PowerManager::class.java) }

    private var chatWasInFront = false

    /** The last window that an app of the lesson opened. Android tells it even when it hides what is in the window. */
    var window = -1

    /** Where the keyboard begins, or 0 when it is closed. The bar at the bottom then sits above it. */
    var keyboardTop = 0
        private set

    /** There is a place to write on the screen, so the next button may come only after writing. */
    var field = false
        private set

    /** The apps of the lesson that is running. Nothing else is looked at. */
    var allowed = emptySet<String>()

    fun read(): Screen? {
        if (!power.isInteractive) return blank("off")
        val dm = service.resources.displayMetrics
        val full = Rect()
        val windows = service.windows // front to back
        var keyboard: Rect? = null
        keyboardTop = 0
        for (w in windows) {
            w.getBoundsInScreen(full)
            when (w.type) {
                AccessibilityWindowInfo.TYPE_INPUT_METHOD -> { keyboard = Rect(full); keyboardTop = full.top }
                // An open notification shade or the lock screen covers everything below it.
                AccessibilityWindowInfo.TYPE_SYSTEM ->
                    if (full.height() > dm.heightPixels / 2 && full.width() > dm.widthPixels / 2) return blank("system")
                AccessibilityWindowInfo.TYPE_APPLICATION -> if (!w.isInPictureInPictureMode) {
                    val root = w.root ?: service.rootInActiveWindow?.takeIf { it.windowId == w.id }
                    val pkg = root?.packageName?.toString()
                    if (pkg == null || pkg !in allowed) {
                        // Some pages of the phone, such as the Wi-Fi list, are hidden from apps like this one.
                        if (pkg == null && w.id == window) return blank("hidden").copy(allowed = true, sensitive = true)
                        // Android does not name the owner of its permission question, nor list what is under it.
                        // It is a box with space on every side, opened while the chat app was in front.
                        val box = full.left > 0 && full.right < dm.widthPixels && full.height() < dm.heightPixels * 9 / 10
                        val asks = if (pkg != null) asks(pkg) else chatWasInFront && box
                        if (pkg == null && !asks) return null
                        if (!asks) chatWasInFront = false
                        return blank(pkg ?: "unknown").copy(phoneAsks = asks)
                    }
                    chatWasInFront = true
                    return read(root, pkg, keyboard)
                }
            }
        }
        // Now and then Android leaves the open app out of that list for a while, but still names it when asked directly.
        val root = service.rootInActiveWindow ?: return null
        val pkg = root.packageName?.toString()
        if (pkg == null || pkg !in allowed) return null
        chatWasInFront = true
        return read(root, pkg, keyboard)
    }

    /** The phone's own questions and its photo picker open on top of the chat app. */
    private fun asks(pkg: String) = pkg.endsWith("permissioncontroller") || pkg.endsWith("packageinstaller") ||
        pkg.endsWith("photopicker") || pkg.endsWith("providers.media.module")

    private fun blank(pkg: String) = Screen(pkg, false, 1, 1, emptyList())

    private fun read(root: AccessibilityNodeInfo, pkg: String, keyboard: Rect?): Screen {
        val size = Rect()
        if (Build.VERSION.SDK_INT >= 30)
            size.set(service.getSystemService(android.view.WindowManager::class.java).maximumWindowMetrics.bounds)
        else service.resources.displayMetrics.let { size.set(0, 0, it.widthPixels, it.heightPixels) }
        val out = ArrayList<UiNode>()
        val w = Walk(out, rows = pkg == SETTINGS)
        w.go(root, emptyList(), false, 0)
        field = w.field || keyboard != null
        val nodes = if (keyboard == null) out else out.filterNot { keyboard.contains((it.box.l + it.box.r) / 2, (it.box.t + it.box.b) / 2) }
        return Screen(pkg, true, size.width().coerceAtLeast(1), size.height().coerceAtLeast(1), nodes, w.password || Private.screen(front))
    }

    fun name(e: android.view.accessibility.AccessibilityEvent) = Concept.of(e.contentDescription)
        ?: Concept.of(if (e.packageName?.toString() == SETTINGS) e.text.firstOrNull() else e.text.singleOrNull())

    /** The tapped control, described the same way as controls on a screen. */
    fun describe(source: AccessibilityNodeInfo): UiNode? {
        if (source.isPassword || Private.id(StepMaker.idName(source.viewIdResourceName)) || Private.screen(front)) return null
        // A key pressed on a password screen says something about the password.
        if (source.window?.root?.let { hasPassword(it, IntArray(1)) } == true) return null
        var inList = isList(source, itemOnly = true)
        var p = source.parent
        var depth = 0
        while (p != null && depth++ < 40 && !inList) { inList = isList(p, itemOnly = false); p = p.parent }
        val out = ArrayList<UiNode>()
        // On a web page it is enough to know that something was pressed: the learner does that part alone.
        if (inWebPage(source)) return Rect().also { source.getBoundsInScreen(it) }.let {
            UiNode(null, null, "", emptyList(), Box(it.left, it.top, it.right, it.bottom), true, inList = true)
        }
        Walk(out, needVisible = false, rows = source.packageName?.toString() == SETTINGS).go(source, emptyList(), inList, 0)
        val r = Rect().also { source.getBoundsInScreen(it) }
        val box = Box(r.left, r.top, r.right, r.bottom)
        // A tab that was just pressed is open, and an open tab no longer counts as clickable.
        return (out.firstOrNull { it.path.isEmpty() } ?: return null).copy(box = box, clickable = true)
    }

    private class Walk(val out: MutableList<UiNode>, val needVisible: Boolean = true, val rows: Boolean = false) {
        var password = false
        var field = false
        private var seen = 0
        private val rect = Rect()

        /** Returns what labels are inside: a null entry means "some text we do not know". */
        fun go(n: AccessibilityNodeInfo, path: List<Int>, inListAbove: Boolean, depth: Int): Set<Concept?> {
            if (depth > 60 || ++seen > 2500 || needVisible && !n.isVisibleToUser) return emptySet()
            if (n.isPassword) password = true
            if (n.isEditable) field = true
            val inList = inListAbove || isList(n, itemOnly = true)
            val below = LinkedHashSet<Concept?>()
            // A web page can be anything, a bank too. Only a password field is noticed there; its buttons are left alone.
            if (n.className?.toString()?.endsWith("WebView") == true) { if (!password) password = hasPassword(n, IntArray(1)); return emptySet() }
            val listBelow = inList || isList(n, itemOnly = false)
            for (i in 0 until n.childCount) n.getChild(i)?.let { below += go(it, path + i, listBelow, depth + 1) }

            // What the user types is never looked at, not even to compare it.
            val own = if (n.isEditable) null else n.contentDescription?.ifBlank { null } ?: n.text?.ifBlank { null }
            val labels: Set<Concept?> = if (own != null) setOf(Concept.of(own)) else below
            // A plain title can be "selected" only to make its long text move. That is not an open tab.
            val tab = n.isSelected && n.className?.toString() != "android.widget.TextView"
            if ((n.isClickable || tab) && n.isEnabled) {
                n.getBoundsInScreen(rect)
                val digit = Keys.id(n.viewIdResourceName?.substringAfter(":id/")) || own != null && isKey(own) || own == null && n.childCount in 1..3 && n.getChild(0)?.text?.let { isKey(it) } == true
                if (rect.width() > 0 && rect.height() > 0) out += UiNode(
                    if (digit) null else StepMaker.idName(n.viewIdResourceName),
                    // A row in the phone's settings has its name first and then a line of details.
                    if (rows) labels.firstOrNull() else labels.singleOrNull(),
                    n.className?.toString()?.take(120)?.takeIf { it.matches(Regex("[A-Za-z0-9_.$]*")) } ?: "",
                    path, Box(rect.left, rect.top, rect.right, rect.bottom), n.isClickable, inList, digit, n.isSelected,
                )
            }
            return if (own != null) labels + below else below
        }
    }

    private companion object {
        const val SETTINGS = "com.android.settings"

        /** A key of a dial pad, calculator or clock: "7", "2 ABC", "07:00". */
        fun isKey(s: CharSequence) = Keys.label(s)

        fun hasPassword(n: AccessibilityNodeInfo, seen: IntArray): Boolean {
            if (n.isPassword) return true
            if (++seen[0] > 1500) return false
            for (i in 0 until n.childCount) if (n.getChild(i)?.let { hasPassword(it, seen) } == true) return true
            return false
        }

        fun inWebPage(n: AccessibilityNodeInfo): Boolean {
            var p: AccessibilityNodeInfo? = n
            var depth = 0
            while (p != null && depth++ < 60) { if (p.className?.toString()?.endsWith("WebView") == true) return true; p = p.parent }
            return false
        }

        fun isList(n: AccessibilityNodeInfo, itemOnly: Boolean): Boolean {
            if (n.collectionItemInfo != null) return true
            if (itemOnly) return false
            val c = n.className ?: ""
            return n.collectionInfo != null || c.endsWith("RecyclerView") || c.endsWith("ListView") || c.endsWith("GridView")
        }
    }
}
