package it.lorefice.fabscan.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import it.lorefice.fabscan.core.Adjust
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.Filter
import it.lorefice.fabscan.core.ImageOps
import it.lorefice.fabscan.core.Page
import it.lorefice.fabscan.core.PageLayout
import it.lorefice.fabscan.core.PdfImagePage
import it.lorefice.fabscan.core.PdfWriter
import it.lorefice.fabscan.core.ScanDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class Renderer(private val store: ArchiveStore) {
    private companion object {
        /** Risoluzione del bianco e nero nel PDF: a 1 bit costa poco, quindi più alta di colori e grigi (200). */
        const val BW_DPI = 250
    }

    suspend fun pageBitmap(doc: ScanDocument, page: Page, maxSide: Int): Bitmap =
        withContext(Dispatchers.Default) { previewBitmap(doc, page, maxSide) }

    suspend fun writeThumb(doc: ScanDocument) {
        withContext(Dispatchers.Default) {
            val page = doc.pages.firstOrNull() ?: return@withContext
            val bitmap = previewBitmap(doc, page, 360)
            try {
                val target = store.thumbFile(doc)
                target.parentFile?.mkdirs()
                val tmp = File(target.parentFile, target.name + ".tmp")
                FileOutputStream(tmp).use { bitmap.compress(Bitmap.CompressFormat.JPEG, 80, it) }
                if (!tmp.renameTo(target)) {
                    tmp.copyTo(target, overwrite = true)
                    tmp.delete()
                }
            } finally {
                bitmap.recycle()
            }
        }
    }

    suspend fun buildPdf(doc: ScanDocument, out: OutputStream) {
        withContext(Dispatchers.Default) {
            val pages = ArrayList<PdfImagePage>(doc.pages.size)
            for (page in doc.pages) {
                val rotation = normalizedRotation(page.rotation)
                val (orientedW, orientedH) = orientedSize(store.pageFile(doc, page), rotation)
                val filter = page.filter ?: doc.filter
                if (filter == Filter.BW) {
                    // Il bianco e nero va nel PDF come immagine a 1 bit: pochi KB a pagina e testo nitido.
                    val (renderW, renderH) = PageLayout.renderSizePx(orientedW, orientedH, BW_DPI)
                    val base = renderBase(doc, page, renderW, renderH)
                    val w = base.width
                    val h = base.height
                    val pixels = IntArray(w * h)
                    base.getPixels(pixels, 0, w, 0, 0, w, h)
                    base.recycle()
                    val bits = ImageOps.bwPacked(pixels, w, h, k = ImageOps.kFromDarkness(doc.adjust.darkness))
                    val (widthPt, heightPt) = PageLayout.pageSizePt(w, h)
                    pages.add(PdfImagePage(PdfWriter.deflate(bits), w, h, false, widthPt, heightPt, mono = true))
                } else {
                    val (renderW, renderH) = PageLayout.renderSizePx(orientedW, orientedH)
                    val bitmap = renderToSize(doc, page, renderW, renderH)
                    val quality = if (filter == Filter.GREY) 70 else 75
                    val jpeg = ByteArrayOutputStream().also { bitmap.compress(Bitmap.CompressFormat.JPEG, quality, it) }
                    bitmap.recycle()
                    val (widthPt, heightPt) = PageLayout.pageSizePt(renderW, renderH)
                    // Android non scrive JPEG a 1 canale: i grigi restano RGB con R=G=B, quindi DeviceRGB.
                    pages.add(PdfImagePage(jpeg.toByteArray(), renderW, renderH, false, widthPt, heightPt))
                }
            }
            PdfWriter.write(pages, out, doc.name)
        }
    }

    private fun previewBitmap(doc: ScanDocument, page: Page, maxSide: Int): Bitmap {
        val rotation = normalizedRotation(page.rotation)
        val (orientedW, orientedH) = orientedSize(store.pageFile(doc, page), rotation)
        val scale = min(1.0, maxSide.toDouble() / max(orientedW, orientedH))
        val targetW = max(1, (orientedW * scale).roundToInt())
        val targetH = max(1, (orientedH * scale).roundToInt())
        return renderToSize(doc, page, targetW, targetH)
    }

    private fun renderToSize(doc: ScanDocument, page: Page, targetW: Int, targetH: Int): Bitmap =
        applyFilter(renderBase(doc, page, targetW, targetH), page.filter ?: doc.filter, doc.adjust)

    /** Immagine della pagina ridimensionata e ruotata, senza filtro. */
    private fun renderBase(doc: ScanDocument, page: Page, targetW: Int, targetH: Int): Bitmap {
        val rotation = normalizedRotation(page.rotation)
        val swapped = rotation == 90 || rotation == 270
        val preW = if (swapped) targetH else targetW
        val preH = if (swapped) targetW else targetH
        var bitmap = decodeToSize(store.pageFile(doc, page), preW, preH)
        if (rotation != 0) {
            val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
            val rotated = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
            if (rotated != bitmap) bitmap.recycle()
            bitmap = rotated
        }
        return bitmap
    }

    private fun applyFilter(source: Bitmap, filter: Filter, adjust: Adjust): Bitmap {
        if (filter == Filter.ORIGINAL && adjust.brightness == 0 && adjust.contrast == 0) return source
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)
        val result = when (filter) {
            Filter.ORIGINAL -> ImageOps.adjust(pixels, adjust.brightness, adjust.contrast)
            Filter.GREY -> ImageOps.adjust(ImageOps.grey(pixels), adjust.brightness, adjust.contrast)
            Filter.COLOR -> ImageOps.adjust(ImageOps.enhance(pixels, w, h), adjust.brightness, adjust.contrast)
            Filter.BW -> ImageOps.bw(pixels, w, h, k = ImageOps.kFromDarkness(adjust.darkness))
        }
        val filtered = Bitmap.createBitmap(result, w, h, Bitmap.Config.ARGB_8888)
        source.recycle()
        return filtered
    }

    private fun decodeToSize(file: File, width: Int, height: Int): Bitmap {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val srcW = bounds.outWidth
        val srcH = bounds.outHeight
        require(srcW > 0 && srcH > 0) { "Immagine non leggibile: ${file.name}" }

        val targetLong = max(width, height)
        var sample = 1
        while (max(srcW, srcH) / (sample * 2) >= targetLong) sample *= 2

        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = requireNotNull(BitmapFactory.decodeFile(file.absolutePath, opts)) {
            "Decodifica non riuscita: ${file.name}"
        }
        if (decoded.width == width && decoded.height == height) return decoded
        val scaled = Bitmap.createScaledBitmap(decoded, width, height, true)
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    private fun orientedSize(file: File, rotation: Int): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        val w = bounds.outWidth
        val h = bounds.outHeight
        require(w > 0 && h > 0) { "Immagine non leggibile: ${file.name}" }
        return if (rotation == 90 || rotation == 270) h to w else w to h
    }

    private fun normalizedRotation(degrees: Int): Int = ((degrees % 360) + 360) % 360
}
