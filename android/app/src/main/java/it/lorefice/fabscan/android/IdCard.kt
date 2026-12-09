package it.lorefice.fabscan.android

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import it.lorefice.fabscan.core.IdCardLayout
import it.lorefice.fabscan.core.IdCardSize
import it.lorefice.fabscan.core.IdCardType
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlin.math.max

/** Compone fronte e retro di un documento d'identità su un foglio A4 (come una fotocopia). */
object IdCard {
    private const val DPI = 200

    /** Crea l'immagine A4 (JPEG) in una cartella temporanea e ne restituisce il file. */
    fun compose(ctx: Context, front: File, back: File?, size: IdCardSize, type: IdCardType = IdCardType.CARTA_IDENTITA): File {
        val (pageW, pageH) = IdCardLayout.pagePx(DPI)
        val boxes = IdCardLayout.boxes(DPI, size, hasBack = back != null, type = type)
        val sheet = Bitmap.createBitmap(pageW, pageH, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(sheet)
            canvas.drawColor(Color.WHITE)
            val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
            val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 2f
                color = Color.rgb(190, 190, 190)
            }
            listOfNotNull(front, back).forEachIndexed { i, file ->
                val image = decode(file, boxes[i].w * 2, boxes[i].h * 2)
                try {
                    val r = IdCardLayout.fit(image.width, image.height, boxes[i])
                    canvas.drawBitmap(image, null, Rect(r.x, r.y, r.x + r.w, r.y + r.h), paint)
                    canvas.drawRect(r.x.toFloat(), r.y.toFloat(), (r.x + r.w).toFloat(), (r.y + r.h).toFloat(), border)
                } finally {
                    image.recycle()
                }
            }
            val dir = File(ctx.cacheDir, "incoming").apply { mkdirs() }
            val target = File(dir, "id-${UUID.randomUUID()}.jpg")
            FileOutputStream(target).use { sheet.compress(Bitmap.CompressFormat.JPEG, 90, it) }
            return target
        } finally {
            sheet.recycle()
        }
    }

    /** Legge l'immagine già ridotta a una misura vicina a quella che serve. */
    private fun decode(file: File, wantW: Int, wantH: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        require(bounds.outWidth > 0 && bounds.outHeight > 0) { "Immagine non leggibile" }
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= wantW && bounds.outHeight / (sample * 2) >= wantH) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = max(1, sample) }
        return requireNotNull(BitmapFactory.decodeFile(file.absolutePath, opts)) { "Immagine non leggibile" }
    }
}
