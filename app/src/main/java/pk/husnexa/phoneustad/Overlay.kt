package pk.husnexa.phoneustad

import android.accessibilityservice.AccessibilityService
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.SystemClock
import android.view.*
import android.view.WindowManager.LayoutParams.*
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import pk.husnexa.phoneustad.core.Box
import kotlin.math.sin

/** With very large phone text a long word may not fit in a narrow button. Smaller letters are better than a word cut in two. */
fun TextView.keepWords(width: Float) {
    val room = width - paddingLeft - paddingRight - 2
    val widest = text.split(' ', '\n').maxOf { paint.measureText(it) }
    if (widest > room && room > 0) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize * room / widest)
}

/** Everything drawn over WhatsApp: the ring, which lets every touch through, and the message panel. */
class Overlay(private val s: AccessibilityService, private val onOutsideTouch: (Long) -> Unit) {
    private val wm = s.getSystemService(WindowManager::class.java)
    private val dp = s.resources.displayMetrics.density
    private var ring: Ring? = null
    private var panel: LinearLayout? = null
    private var panelPlace = 0
    private var shown: Any? = null
    private var catcher: View? = null
    var rtl = false
    var keyboardTop = 0 // 0: closed
    private var lift = 0
    private var moved = false // the person moved the panel out of the way

    fun point(box: Box?) {
        if (box == null) { ring?.let { remove(it) }; ring = null; return }
        val v = ring ?: Ring().also {
            val p = params(MATCH_PARENT, MATCH_PARENT, FLAG_NOT_TOUCHABLE or FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_NO_LIMITS or FLAG_LAYOUT_IN_SCREEN)
            add(it, p)
            ring = it
        }
        if (v.box != box) { v.box = box; v.invalidate() }
    }

    class Btn(val text: String, val action: () -> Unit)

    fun message(text: String, usual: Int, color: Int, buttons: List<Btn>, movable: Boolean = false) {
        val place = if (movable && moved) (if (usual == BOTTOM) TOP else BOTTOM) else usual
        val key = listOf(text, place, color, buttons.map { it.text })
        val up = if (place == BOTTOM && keyboardTop > 0) screenHeight() - keyboardTop + px(6) else 0
        if (up != lift) {
            lift = up
            panel?.takeIf { place == panelPlace }?.let { v -> if (v.isAttachedToWindow) wm.updateViewLayout(v, (v.layoutParams as WindowManager.LayoutParams).apply { y = away(place) }) }
        }
        if (key == shown) return
        shown = key
        // Keep the same window when only the words change: a touch during a swap would go unnoticed.
        val keep = panel?.takeIf { place == panelPlace }
        val v = (keep ?: LinearLayout(s)).apply {
            removeAllViews()
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            orientation = LinearLayout.VERTICAL
            background = GradientDrawable().apply { setColor(color); cornerRadius = 20 * dp; setStroke((2 * dp).toInt(), Color.WHITE) }
            setPadding(px(18), px(14), px(18), px(10))
            val words = TextView(s).apply { this.text = text; textSize = 21f; setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD }
            addView(LinearLayout(s).apply {
                isBaselineAligned = false
                addView(words, LinearLayout.LayoutParams(0, -2, 1f))
                // The panel can hide a button or a chat: this moves it to the other end of the screen.
                if (movable) addView(TextView(s).apply {
                    this.text = if (place == BOTTOM) "▲" else "▼"; textSize = 26f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                    setOnClickListener { moved = !moved; message(text, usual, color, buttons, true) }
                }, LinearLayout.LayoutParams(px(52), px(52)))
            })
            // Four buttons side by side would be too narrow.
            for (part in buttons.chunked(if (buttons.size > 3) 2 else 3)) { val row = LinearLayout(s).apply { isBaselineAligned = false }
            for (b in part) row.addView(Button(s).apply {
                this.text = b.text; textSize = 18f; isAllCaps = false; minHeight = px(56)
                setTextColor(Color.BLACK); setPadding(px(6), 0, px(6), 0)
                background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = 14 * dp }
                keepWords((s.resources.displayMetrics.widthPixels * 0.96f - px(36)) / part.size - px(6))
                setOnClickListener { b.action() }
            }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(px(3), px(10), px(3), px(4)) })
            addView(row) }
            setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_OUTSIDE) onOutsideTouch(e.eventTime); false }
        }
        if (keep != null) return
        val old = panel
        val p = params(MATCH_PARENT, WRAP_CONTENT, FLAG_NOT_FOCUSABLE or FLAG_WATCH_OUTSIDE_TOUCH or FLAG_LAYOUT_IN_SCREEN)
        p.gravity = place
        p.y = away(place)
        p.horizontalMargin = 0.02f
        add(v, p)
        panel = v
        panelPlace = place
        old?.let { remove(it) }
    }

    /**
     * "Mark it myself": the next touch is caught here and does not reach WhatsApp. [boxes] are outlined.
     * Show the message after this call, so its buttons stay on top.
     */
    fun catchTouch(boxes: List<Pair<Box, String?>>, onTouch: (Int, Int) -> Unit) {
        stopCatching()
        val v = Outlines(boxes)
        panel?.let { remove(it) } // the question comes as a new window on top
        panel = null
        shown = null
        v.setOnTouchListener { _, e ->
            if (e.action == MotionEvent.ACTION_UP) { stopCatching(); onTouch(e.rawX.toInt(), e.rawY.toInt()) }
            true
        }
        add(v, params(MATCH_PARENT, MATCH_PARENT, FLAG_NOT_FOCUSABLE or FLAG_LAYOUT_IN_SCREEN or FLAG_LAYOUT_NO_LIMITS))
        catcher = v
    }

    /** When the permission is switched off during a lesson, Android refuses new windows a moment before it says so. */
    private fun add(v: View, p: WindowManager.LayoutParams) { try { wm.addView(v, p) } catch (_: WindowManager.BadTokenException) {} }
    private fun remove(v: View) { try { wm.removeViewImmediate(v) } catch (_: IllegalArgumentException) {} }

    private fun stopCatching() { catcher?.let { remove(it) }; catcher = null }

    /** A new step has its button elsewhere, so the panel goes back to its usual end. */
    fun unmove() { moved = false }

    fun clear() {
        point(null)
        stopCatching()
        panel?.let { remove(it) }
        panel = null
        shown = null
        moved = false
    }

    /** Distance from the edge of the screen. */
    private fun away(place: Int) = when (place) { TOP -> px(34); BOTTOM -> maxOf(px(54), lift); else -> 0 }

    @Suppress("DEPRECATION")
    private fun screenHeight() = android.graphics.Point().also { wm.defaultDisplay.getRealSize(it) }.y
    private fun px(v: Int) = (v * dp).toInt()
    private fun params(w: Int, h: Int, flags: Int) =
        WindowManager.LayoutParams(w, h, TYPE_ACCESSIBILITY_OVERLAY, flags, PixelFormat.TRANSLUCENT).apply {
            if (android.os.Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode =
                if (android.os.Build.VERSION.SDK_INT >= 30) LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS else LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }

    private inner class Outlines(val boxes: List<Pair<Box, String?>>) : View(s) {
        private val at = IntArray(2)
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun onDraw(c: Canvas) {
            getLocationOnScreen(at)
            c.drawColor(0x99000000.toInt())
            c.translate(-at[0].toFloat(), -at[1].toFloat())
            for ((b, name) in boxes) {
                val r = RectF(b.l + 2 * dp, b.t + 2 * dp, b.r - 2 * dp, b.b - 2 * dp)
                p.style = Paint.Style.FILL; p.color = 0x55FFFFFF
                c.drawRoundRect(r, 8 * dp, 8 * dp, p)
                p.style = Paint.Style.STROKE; p.color = RING; p.strokeWidth = 3 * dp
                c.drawRoundRect(r, 8 * dp, 8 * dp, p)
                if (name != null) {
                    p.style = Paint.Style.FILL; p.color = Color.WHITE; p.textSize = 16 * dp; p.textAlign = Paint.Align.CENTER
                    p.setShadowLayer(4 * dp, 0f, 0f, Color.BLACK)
                    c.drawText(name, r.centerX(), r.centerY() + 6 * dp, p)
                    p.clearShadowLayer()
                }
            }
        }
    }

    private inner class Ring : View(s) {
        var box: Box? = null
        private val at = IntArray(2)
        private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
        private val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        override fun onDraw(c: Canvas) {
            val b = box ?: return
            getLocationOnScreen(at)
            val beat = (sin(SystemClock.uptimeMillis() / 220.0) * 3 + 3).toFloat() * dp
            val r = RectF(b.l.toFloat(), b.t.toFloat(), b.r.toFloat(), b.b.toFloat())
            r.offset(-at[0].toFloat(), -at[1].toFloat())
            r.inset(-6 * dp - beat, -6 * dp - beat)
            val round = minOf(r.width(), r.height()) / 2
            for ((color, w) in listOf(Color.WHITE to 11f, Color.BLACK to 8f, RING to 6f)) {
                line.color = color; line.strokeWidth = w * dp
                c.drawRoundRect(r, round, round, line)
            }
            // Arrow on the side with more room.
            val down = r.centerY() > height / 2
            val tip = if (down) r.top - 8 * dp else r.bottom + 8 * dp
            val d = if (down) -1 else 1
            val x = r.centerX()
            val a = Path().apply {
                moveTo(x, tip); lineTo(x - 26 * dp, tip + d * 34 * dp); lineTo(x - 11 * dp, tip + d * 34 * dp)
                lineTo(x - 11 * dp, tip + d * 72 * dp); lineTo(x + 11 * dp, tip + d * 72 * dp)
                lineTo(x + 11 * dp, tip + d * 34 * dp); lineTo(x + 26 * dp, tip + d * 34 * dp); close()
            }
            fill.color = RING
            c.drawPath(a, fill)
            line.color = Color.BLACK; line.strokeWidth = 3 * dp
            c.drawPath(a, line)
            postInvalidateDelayed(40)
        }
    }

    companion object {
        const val TOP = Gravity.TOP
        const val MIDDLE = Gravity.CENTER
        const val BOTTOM = Gravity.BOTTOM
        const val GREEN = 0xF20B5D4E.toInt()
        const val RED = 0xF2A3231B.toInt()
        const val BROWN = 0xF26B4300.toInt()
        private const val RING = 0xFFFFB000.toInt()
        private const val MATCH_PARENT = ViewGroup.LayoutParams.MATCH_PARENT
        private const val WRAP_CONTENT = ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
