package it.lorefice.fabscan.core

data class PdfPoint(val x: Float, val y: Float)

data class ViewPoint(val x: Float, val y: Float)

data class PdfRect(val x: Float, val y: Float, val width: Float, val height: Float)

// I punti restituiti sono nello spazio della pagina COME MOSTRATA (rotazione applicata),
// origine in basso a sinistra: è lo spazio in cui l'editor memorizza gli oggetti.
// PdfTools.applyEdits lo riporta allo spazio pagina originale con una trasformazione.
class ViewToPdf(
    pageWidth: Float,
    pageHeight: Float,
    rotation: Int,
    private val bitmapWidth: Int,
    private val bitmapHeight: Int,
    private val scale: Float,
    private val offsetX: Float,
    private val offsetY: Float,
) {
    val displayWidth: Float
    val displayHeight: Float

    init {
        require(rotation == 0 || rotation == 90 || rotation == 180 || rotation == 270) {
            "Rotazione pagina non valida: $rotation"
        }
        require(bitmapWidth > 0 && bitmapHeight > 0) { "Bitmap pagina non valida" }
        require(scale > 0f) { "Zoom non valido" }
        val swapped = rotation == 90 || rotation == 270
        displayWidth = if (swapped) pageHeight else pageWidth
        displayHeight = if (swapped) pageWidth else pageHeight
    }

    fun viewToPdf(x: Float, y: Float): PdfPoint {
        val bx = (x - offsetX) / scale
        val by = (y - offsetY) / scale
        return PdfPoint(
            x = bx * displayWidth / bitmapWidth,
            y = displayHeight - by * displayHeight / bitmapHeight,
        )
    }

    fun pdfToView(x: Float, y: Float): ViewPoint {
        val bx = x * bitmapWidth / displayWidth
        val by = (displayHeight - y) * bitmapHeight / displayHeight
        return ViewPoint(bx * scale + offsetX, by * scale + offsetY)
    }

    fun viewRectToPdf(left: Float, top: Float, right: Float, bottom: Float): PdfRect {
        val a = viewToPdf(left, top)
        val b = viewToPdf(right, bottom)
        val x = minOf(a.x, b.x)
        val y = minOf(a.y, b.y)
        return PdfRect(x, y, abs(a.x - b.x), abs(a.y - b.y))
    }

    private fun abs(v: Float): Float = if (v < 0f) -v else v
}
