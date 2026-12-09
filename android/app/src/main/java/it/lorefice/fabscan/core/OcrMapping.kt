package it.lorefice.fabscan.core

data class OcrPlacement(
    val x: Float,
    val y: Float,
    val width: Float,
    val fontSize: Float,
    val horizontalScaling: Float,
)

object OcrMapping {
    fun place(
        left: Int,
        top: Int,
        right: Int,
        bottom: Int,
        imageWidth: Int,
        imageHeight: Int,
        pageWidth: Float,
        pageHeight: Float,
        textWidthAtSize1: Float,
    ): OcrPlacement {
        val scaleX = pageWidth / imageWidth
        val scaleY = pageHeight / imageHeight
        val lineHeightPt = (bottom - top) * scaleY
        val fontSize = lineHeightPt * 0.8f
        val widthPt = (right - left) * scaleX
        val naturalWidth = textWidthAtSize1 * fontSize
        val scaling = if (naturalWidth > 0f) widthPt / naturalWidth * 100f else 100f
        return OcrPlacement(
            x = left * scaleX,
            y = pageHeight - bottom * scaleY + lineHeightPt * 0.2f,
            width = widthPt,
            fontSize = fontSize,
            horizontalScaling = scaling.coerceIn(10f, 500f),
        )
    }
}
