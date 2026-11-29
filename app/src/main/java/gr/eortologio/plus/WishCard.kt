package gr.eortologio.plus

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.File
import java.io.FileNotFoundException
import kotlin.random.Random

/** Κάρτα ευχών σε εικόνα (1080×1080): «Χρόνια πολλά Μαρία!» — για αποστολή σε Viber / WhatsApp / Messenger. */
object WishCard {
    private const val SIZE = 1080
    const val FILE = "card.png"

    /** Θέματα χρωμάτων· η επιλογή αλλάζει ανά άτομο (κάθε φίλος παίρνει «δική του» κάρτα). */
    private val THEMES = listOf(
        intArrayOf(0xFF4F46E5.toInt(), 0xFF7C3AED.toInt(), 0xFFDB2777.toInt()),
        intArrayOf(0xFF0EA5E9.toInt(), 0xFF6366F1.toInt(), 0xFFA855F7.toInt()),
        intArrayOf(0xFFF97316.toInt(), 0xFFEC4899.toInt(), 0xFF8B5CF6.toInt()),
        intArrayOf(0xFF059669.toInt(), 0xFF0EA5E9.toInt(), 0xFF6366F1.toInt()),
        intArrayOf(0xFFE11D48.toInt(), 0xFFF59E0B.toInt(), 0xFFF97316.toInt()),
    )

    fun render(ctx: Context, h: Hit): Bitmap {
        val seed = (h.person.key + h.date.year).hashCode()
        val rnd = Random(seed)
        val bmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val theme = THEMES[Math.floorMod(seed, THEMES.size)]
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), theme, null, Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), bg)
        // απαλή «λάμψη» στη μέση
        c.drawRect(0f, 0f, SIZE.toFloat(), SIZE.toFloat(), Paint().apply {
            shader = RadialGradient(SIZE / 2f, SIZE * 0.45f, SIZE * 0.6f, 0x40FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP)
        })
        // κομφετί
        val conf = Paint(Paint.ANTI_ALIAS_FLAG)
        val colors = intArrayOf(0xFFFDE68A.toInt(), Color.WHITE, 0xFFFBCFE8.toInt(), 0xFFA7F3D0.toInt(), 0xFFBFDBFE.toInt())
        repeat(70) {
            conf.color = colors[rnd.nextInt(colors.size)]
            conf.alpha = 120 + rnd.nextInt(120)
            val x = rnd.nextFloat() * SIZE
            val y = rnd.nextFloat() * SIZE
            if (y in 300f..800f && x in 120f..960f) return@repeat // όχι πάνω στο κείμενο
            val r = 6f + rnd.nextFloat() * 12f
            if (rnd.nextBoolean()) c.drawCircle(x, y, r, conf)
            else c.drawRoundRect(x, y, x + r * 2.4f, y + r, r / 3, r / 3, conf)
        }

        val emoji = if (h.birthday) "🎂" else "🎉"
        val ep = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 190f; textAlign = Paint.Align.CENTER }
        c.drawText(emoji, SIZE / 2f, 260f, ep)

        val name = Names.vocative(h.person.callName())
        val title = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE; textSize = 92f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(12f, 0f, 4f, 0x55000000)
        }
        drawCentered(c, if (T.en()) (if (h.birthday) "Happy birthday" else "Happy name day") else "Χρόνια πολλά", title, 360f)
        val big = TextPaint(title).apply { textSize = if (name.length > 12) 110f else 150f }
        val nameBottom = drawCentered(c, "$name!", big, 470f)

        val sub = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xF2FFFFFF.toInt(); textSize = 50f; typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val line = when {
            T.en() -> if (h.birthday) "Wishing you a wonderful year!" else "Wishing you health, love and joy!"
            h.birthday -> "Να τα εκατοστήσεις, με υγεία, αγάπη και χαρά!"
            else -> "Να χαίρεσαι το όνομά σου, με υγεία, αγάπη και χαρά!"
        }
        drawCentered(c, line, sub, nameBottom + 50f)

        val foot = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xB3FFFFFF.toInt(); textSize = 30f; textAlign = Paint.Align.CENTER }
        c.drawText(Fmt.long(h.date), SIZE / 2f, SIZE - 70f, foot)
        return bmp
    }

    /** Κεντραρισμένο κείμενο με αναδίπλωση· επιστρέφει το κάτω όριο. */
    private fun drawCentered(c: Canvas, text: String, p: TextPaint, top: Float): Float {
        val w = SIZE - 160
        val l = StaticLayout.Builder.obtain(text, 0, text.length, p, w).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        c.save()
        c.translate(80f, top)
        l.draw(c)
        c.restore()
        return top + l.height
    }

    /** Αποθηκεύει την κάρτα και την ανοίγει σε Viber / WhatsApp / άλλη εφαρμογή (pkg = null → επιλογή). */
    fun send(ctx: Context, h: Hit, bmp: Bitmap, pkg: String?) {
        val dir = File(ctx.cacheDir, "cards").apply { mkdirs() }
        File(dir, FILE).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val uri = Uri.parse("content://${ctx.packageName}.cards/$FILE")
        val i = Intent(Intent.ACTION_SEND).setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, Wishes.message(ctx, h))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        i.clipData = ClipData.newRawUri("card", uri)
        WishLog.record(ctx, h.person, T.t("Κάρτα") + (pkg?.let { " · " + it.substringAfterLast('.') } ?: ""))
        if (pkg != null) {
            try { ctx.startActivity(Intent(i).setPackage(pkg).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) {}
        }
        try {
            ctx.startActivity(Intent.createChooser(i, T.t("Στείλε την κάρτα")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: ActivityNotFoundException) {
            Wishes.toast(ctx, T.t("Δεν βρέθηκε εφαρμογή"))
        }
    }
}

/** Δίνει (μόνο για ανάγνωση) την κάρτα ευχών στην εφαρμογή που τη στέλνει. */
class CardProvider : ContentProvider() {
    private fun file(uri: Uri): File {
        val name = uri.lastPathSegment ?: throw FileNotFoundException()
        if (name != WishCard.FILE) throw FileNotFoundException()
        return File(File(context!!.cacheDir, "cards"), name)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri) = "image/png"

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException()
        return ParcelFileDescriptor.open(file(uri), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE)).apply {
            addRow(arrayOf<Any>("eortologio-card.png", file(uri).length()))
        }

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
    override fun delete(uri: Uri, where: String?, args: Array<out String>?): Int = throw UnsupportedOperationException()
    override fun update(uri: Uri, values: ContentValues?, where: String?, args: Array<out String>?): Int = throw UnsupportedOperationException()
}
