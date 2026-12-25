package pk.husnexa.phoneustad

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.FileNotFoundException

/** Hands out exactly one file, the guides made ready to send, read-only, and only to the app chosen in the share sheet. */
class ShareProvider : ContentProvider() {
    override fun onCreate() = true
    override fun getType(uri: Uri) = TYPE
    override fun query(uri: Uri, projection: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
        val cols = projection?.filter { it == OpenableColumns.DISPLAY_NAME || it == OpenableColumns.SIZE }
            ?: listOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)
        val row = cols.map { if (it == OpenableColumns.SIZE) Store.file(context!!, Store.OUT).length() else NAME }
        return MatrixCursor(cols.toTypedArray(), 1).apply { addRow(row) }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (uri != URI || mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(Store.file(context!!, Store.OUT), ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0

    companion object {
        const val TYPE = "application/octet-stream"
        private const val NAME = "Guide.awaz"
        val URI: Uri = Uri.parse("content://pk.husnexa.phoneustad.share/$NAME")
        fun share(c: Context, guides: List<pk.husnexa.phoneustad.core.Guide>) {
            if (guides.isEmpty() || !Store.save(c, Store.OUT, guides)) {
                android.widget.Toast.makeText(c, if (guides.size > 1) R.string.too_big else R.string.cant_open, android.widget.Toast.LENGTH_LONG).show()
                return
            }
            val i = Intent(Intent.ACTION_SEND).setType(TYPE).putExtra(Intent.EXTRA_STREAM, URI)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            i.clipData = android.content.ClipData.newRawUri("", URI)
            c.startActivity(Intent.createChooser(i, c.getString(R.string.send))
                .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(android.content.ComponentName(c, MainActivity::class.java))))
        }
    }
}
