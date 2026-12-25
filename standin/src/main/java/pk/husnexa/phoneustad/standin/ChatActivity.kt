package pk.husnexa.phoneustad.standin

import android.app.Activity
import android.app.Dialog
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.view.*
import android.widget.*

/**
 * A fake chat app with the same kind of path as WhatsApp: chat list, chat, attach menu, photos, send.
 * Modes imitate other phones: "same", "urdu" (Urdu names, no ids, other places), "ids" (unknown names,
 * ids only), "silent" (taps are not reported), "missing" (no Gallery button),
 * "pin" (a keypad with a password field before the attach menu), "ask" (Android asks for permission at Gallery).
 */
open class ChatActivity : Activity() {
    private lateinit var mode: String
    private var screen = 0
    private var sheet: Dialog? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val p = getSharedPreferences("m", 0)
        intent.getStringExtra("mode")?.let { p.edit().putString("m", it).commit() }
        mode = p.getString("m", "same")!!
        chats()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { when (screen) { 0 -> finish(); 1 -> chats(); else -> chat() } }

    private fun px(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun name(en: String, ur: String) = when (mode) { "urdu" -> ur; "ids" -> "Zzz $en"; else -> en }

    /** Real apps change screen a moment after the press. "silent" does it inside the press: then Android
     *  never reports the tap, because the button is already gone. */
    private fun go(act: () -> Unit) { if (mode == "silent") act() else window.decorView.postDelayed({ act() }, 60) }

    private fun page(n: Int, title: String): LinearLayout {
        screen = n
        val l = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.WHITE); fitsSystemWindows = true }
        l.addView(TextView(this).apply { text = title; textSize = 24f; setPadding(px(16), px(16), px(16), px(16)); setBackgroundColor(0xFFDDEEDD.toInt()) })
        setContentView(l)
        return l
    }

    private fun btn(id: Int, en: String, ur: String, visibleText: Boolean = false, act: () -> Unit): View {
        val v = Button(this)
        if (mode != "urdu") v.id = id
        v.text = if (visibleText) name(en, ur) else en.take(1)
        if (!visibleText) v.contentDescription = name(en, ur)
        v.setOnClickListener { go(act) }
        // Like some modern screens: a finger works, but Android is never told that a button was pressed.
        if (mode == "silent") v.setOnTouchListener { _, e -> if (e.action == MotionEvent.ACTION_UP) act(); true }
        v.addOnLayoutChangeListener { _, _, _, _, _, _, _, _, _ ->
            v.post { val a = IntArray(2); v.getLocationOnScreen(a); Log.i("Standin", "$en ${a[0] + v.width / 2} ${a[1] + v.height / 2}") }
        }
        return v
    }

    private fun chats() {
        val l = page(0, "Chats")
        val names = listOf("Ali Bhai SECRETNAME", "Khala SECRETNAME", "Send", "Daftar SECRETNAME")
        l.addView(ListView(this).apply {
            adapter = object : ArrayAdapter<String>(context, android.R.layout.simple_list_item_2, android.R.id.text1, names) {
                override fun getView(i: Int, v: View?, g: ViewGroup) = super.getView(i, v, g).also {
                    it.findViewById<TextView>(android.R.id.text2).text = "SECRETMESSAGE photo"
                }
            }
            setOnItemClickListener { _, _, _, _ -> go { chat() } }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun chat() {
        val l = page(1, "Ali Bhai SECRETNAME")
        l.addView(TextView(this).apply { text = "SECRETMESSAGE kal milte hain"; textSize = 20f; setPadding(px(16), px(16), 0, 0) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(this)
        val entry = EditText(this).apply { hint = "Message"; id = R.id.entry }
        val attach = btn(R.id.input_attach_button, "Attach", "منسلک کریں") { if (mode == "pin") pin() else sheet() }
        val cam = btn(R.id.camera_btn, "Camera", "کیمرہ") { toast("camera") }
        val order = if (mode == "urdu") listOf(cam, attach, entry) else listOf(entry, attach, cam)
        for (v in order) row.addView(v, if (v === entry) LinearLayout.LayoutParams(0, -2, 1f) else LinearLayout.LayoutParams(px(64), px(64)))
        l.addView(row)
    }

    private fun sheet() {
        val row = LinearLayout(this).apply { setBackgroundColor(Color.WHITE); setPadding(px(8), px(24), px(8), px(24)); if (mode == "urdu") orientation = LinearLayout.VERTICAL }
        fun item(id: Int, en: String, ur: String, a: () -> Unit) = row.addView(btn(id, en, ur, true) { sheet?.dismiss(); a() }, LinearLayout.LayoutParams(-2, px(64)))
        item(R.id.pickfiletype_document_holder, "Document", "دستاویز") { toast("document") }
        item(R.id.pickfiletype_camera_holder, "Camera", "کیمرہ") { toast("camera") }
        if (mode != "missing") item(R.id.pickfiletype_gallery_holder, "Gallery", "گیلری") { if (mode == "ask") requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 1) else photos() }
        sheet = Dialog(this).apply {
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setContentView(row)
            window!!.setGravity(Gravity.BOTTOM); window!!.setLayout(-1, -2)
            show()
        }
    }

    override fun onRequestPermissionsResult(c: Int, p: Array<out String>, g: IntArray) = photos()

    private fun pin() {
        val l = page(4, "PIN")
        l.addView(EditText(this).apply { inputType = 0x12; showSoftInputOnFocus = false })
        for ((id, d) in listOf(R.id.camera_btn to "Seven", R.id.send to "Nine")) l.addView(btn(id, d, d, true) {})
        l.addView(btn(R.id.pickfiletype_camera_holder, "Next", "اگلا", true) { chat(); sheet() })
    }

    private fun photos() {
        val l = page(2, "Photos")
        l.addView(GridView(this).apply {
            numColumns = 3
            adapter = object : BaseAdapter() {
                override fun getCount() = 9
                override fun getItem(i: Int) = i
                override fun getItemId(i: Int) = i.toLong()
                override fun getView(i: Int, v: View?, g: ViewGroup) = ImageView(context).apply {
                    setBackgroundColor(Color.HSVToColor(floatArrayOf(i * 40f, .5f, .8f))); minimumHeight = px(110)
                    contentDescription = "Photo SECRETPHOTO $i"
                }
            }
            setOnItemClickListener { _, _, _, _ -> go { preview() } }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
    }

    private fun preview() {
        val l = page(3, "Preview")
        l.addView(View(this).apply { setBackgroundColor(0xFF88BBCC.toInt()) }, LinearLayout.LayoutParams(-1, 0, 1f))
        val row = LinearLayout(this).apply { gravity = if (mode == "urdu") Gravity.START else Gravity.END }
        row.addView(btn(R.id.send, "Send", "بھیجیں") { toast("Bhej di"); Log.i("Standin", "SENT"); chat() }, LinearLayout.LayoutParams(px(72), px(72)))
        l.addView(row)
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}

/** Named like the payment screens inside WhatsApp. */
class PaymentActivity : ChatActivity()
