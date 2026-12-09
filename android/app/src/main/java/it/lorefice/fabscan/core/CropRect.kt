package it.lorefice.fabscan.core

data class PdfBoxRect(val x: Float, val y: Float, val width: Float, val height: Float)

data class CropRect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) {
            "Ritaglio fuori dalla pagina"
        }
        // Tolleranza: 0.55f - 0.5f in float è appena sotto 0.05.
        require(right - left >= MIN_FRACTION - 1e-4f) { "Il ritaglio deve essere largo almeno il 5% della pagina" }
        require(bottom - top >= MIN_FRACTION - 1e-4f) { "Il ritaglio deve essere alto almeno il 5% della pagina" }
    }

    fun toPdfBox(mediaBoxW: Float, mediaBoxH: Float): PdfBoxRect = PdfBoxRect(
        x = left * mediaBoxW,
        y = (1f - bottom) * mediaBoxH,
        width = (right - left) * mediaBoxW,
        height = (bottom - top) * mediaBoxH,
    )

    companion object {
        const val MIN_FRACTION = 0.05f
        val FULL = CropRect(0f, 0f, 1f, 1f)
    }
}
