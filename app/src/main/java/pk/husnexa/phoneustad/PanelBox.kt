package pk.husnexa.phoneustad

import android.app.Service
import android.content.Context
import android.graphics.*
import android.graphics.drawable.*
import android.os.Build
import android.view.*
import android.view.WindowManager.LayoutParams.*
import android.widget.*

/** With very large phone text a long word may not fit in a narrow button. Smaller letters are better than a word cut in two. */
fun TextView.keepWords(width: Float) {
    val room = width - paddingLeft - paddingRight - 2
    val widest = text.split(' ', '\n').maxOf { paint.measureText(it) }
    if (widest > room && room > 0) setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, textSize * room / widest)
}

/** The box that lies over the other app. It is only a window of this app: it cannot see what is under it, and presses nothing. */
class PanelBox(private val s: Service, private val words: Context, private val paper: Int, private val onOutside: () -> Unit) {
    class Btn(val text: String, val strong: Boolean = false, val act: () -> Unit)

    private val wm = s.getSystemService(WindowManager::class.java)
    private val dp = s.resources.displayMetrics.density
    private var box: View? = null

    fun hide() { box?.let { remove(it) }; box = null }
    private fun remove(v: View) { try { wm.removeViewImmediate(v) } catch (_: IllegalArgumentException) {} }

    /** False when the phone does not let the box show, because the permission was just taken away. */
    fun show(low: Boolean, text: String, hint: String, buttons: List<Btn>, picture: Int? = null, onClose: (() -> Unit)? = null, onMove: () -> Unit = {}): Boolean {
        val old = box
        val rtl = words.resources.configuration.layoutDirection == View.LAYOUT_DIRECTION_RTL
        val v = LinearLayout(words).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
            background = GradientDrawable().apply { setColor(paper); cornerRadius = 20 * dp; setStroke(px(2), Color.WHITE) }
            setPadding(px(14), px(12), px(14), px(8))
            // Android says that the screen was touched beside the box, not where.
            setOnTouchListener { _, e -> if (e.actionMasked == MotionEvent.ACTION_OUTSIDE) onOutside(); false }
        }
        val top = LinearLayout(words).apply { gravity = Gravity.CENTER_VERTICAL }
        if (picture != null) top.addView(ImageView(words).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO // the words say it
            setImageResource(picture); setPadding(px(14), px(14), px(14), px(14))
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE); setStroke(px(5), AMBER) }
        }, LinearLayout.LayoutParams(px(72), px(72)).apply { marginEnd = px(12) })
        fun line(t: String, size: Float, bold: Boolean) = TextView(words).apply {
            this.text = t; textSize = size; setTextColor(Color.WHITE); if (bold) typeface = Typeface.DEFAULT_BOLD
            textDirection = if (rtl) View.TEXT_DIRECTION_RTL else View.TEXT_DIRECTION_LTR
            keepWords(s.resources.displayMetrics.widthPixels * 0.96f - px(28 + (if (picture != null) 84 else 0) + (if (onClose != null) 48 else 0)))
        }
        top.addView(LinearLayout(words).apply {
            orientation = LinearLayout.VERTICAL
            addView(line(text, 20f, true))
            if (hint.isNotEmpty()) addView(line(hint, 16f, false))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        if (onClose != null) top.addView(LinearLayout(words).apply {
            orientation = LinearLayout.VERTICAL
            for ((sign, about, act) in listOf(Triple("✕", words.getString(R.string.close), onClose), Triple(if (low) "▲" else "▼", words.getString(R.string.move), onMove)))
                addView(TextView(words).apply {
                    this.text = sign; contentDescription = about; textSize = 24f; background = pressed(null, Color.WHITE, 24); setTextColor(Color.WHITE); gravity = Gravity.CENTER; setOnClickListener { act() }
                }, LinearLayout.LayoutParams(px(48), px(48)))
        })
        // With very large letters the words can be long; the buttons must stay on the screen.
        val high = s.resources.displayMetrics.heightPixels * 45 / 100
        v.addView(object : ScrollView(words) {
            override fun onMeasure(w: Int, h: Int) = super.onMeasure(w, MeasureSpec.makeMeasureSpec(high, MeasureSpec.AT_MOST))
        }.apply { addView(top) })
        val row = LinearLayout(words).apply { isBaselineAligned = false }
        for (b in buttons) row.addView(Button(words).apply {
            this.text = b.text; textSize = 18f; isAllCaps = false; minHeight = px(56); setTextColor(Color.BLACK); setPadding(px(6), 0, px(6), 0)
            background = pressed(GradientDrawable().apply { setColor(if (b.strong) AMBER else Color.WHITE); cornerRadius = 14 * dp }, Color.BLACK, 14)
            keepWords((s.resources.displayMetrics.widthPixels * 0.96f - px(28)) / buttons.size - px(6))
            setOnClickListener { b.act() }
        }, LinearLayout.LayoutParams(0, -1, 1f).apply { setMargins(px(3), px(8), px(3), px(4)) })
        v.addView(row)

        // Above the keyboard, never on it: they have to write.
        val p = WindowManager.LayoutParams(-1, -2, TYPE_APPLICATION_OVERLAY, FLAG_NOT_FOCUSABLE or FLAG_WATCH_OUTSIDE_TOUCH or FLAG_ALT_FOCUSABLE_IM or FLAG_LAYOUT_IN_SCREEN, PixelFormat.TRANSLUCENT)
        p.gravity = if (low) Gravity.BOTTOM else Gravity.TOP
        p.horizontalMargin = 0.02f
        p.y = px(if (low) 60 else 34)
        if (Build.VERSION.SDK_INT >= 30) { p.fitInsetsTypes = WindowInsets.Type.systemBars() or WindowInsets.Type.ime(); p.y = px(6) }
        try { wm.addView(v, p) } catch (_: RuntimeException) { return false }
        box = v
        old?.let { remove(it) }
        return true
    }

    /** Shows under the finger that the button was felt. */
    private fun pressed(face: Drawable?, wave: Int, round: Int) = RippleDrawable(android.content.res.ColorStateList.valueOf(wave and 0xFFFFFF or 0x50000000), face,
        GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = round * dp })

    private fun px(v: Int) = (v * dp).toInt()

    companion object {
        const val GREEN = 0xF20B5D4E.toInt()
        const val RED = 0xF2A3231B.toInt()
        private const val AMBER = 0xFFFFB000.toInt()
    }
}
