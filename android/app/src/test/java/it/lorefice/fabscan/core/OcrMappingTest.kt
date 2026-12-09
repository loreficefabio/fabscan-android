package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class OcrMappingTest {
    // Immagine 1000x2000 px su pagina 500x1000 pt: scala 0.5.
    private fun place(textWidthAtSize1: Float): OcrPlacement = OcrMapping.place(
        left = 100, top = 200, right = 600, bottom = 300,
        imageWidth = 1000, imageHeight = 2000,
        pageWidth = 500f, pageHeight = 1000f,
        textWidthAtSize1 = textWidthAtSize1,
    )

    @Test
    fun fontSizeIsEightyPercentOfLineHeight() {
        // Riquadro alto 100 px -> 50 pt; fontSize = 50 * 0.8 = 40.
        assertEquals(40f, place(5f).fontSize, 0.01f)
    }

    @Test
    fun xIsLeftEdgeInPoints() {
        assertEquals(50f, place(5f).x, 0.01f)
    }

    @Test
    fun yIsBaselineFromBottomWithTwentyPercentDescent() {
        // pageH - bottomPt + altezzaRigaPt * 0.2 = 1000 - 150 + 10 = 860.
        assertEquals(860f, place(5f).y, 0.01f)
    }

    @Test
    fun widthIsBoxWidthInPoints() {
        assertEquals(250f, place(5f).width, 0.01f)
    }

    @Test
    fun horizontalScalingFillsTheBox() {
        // Testo largo 5 * 40 = 200 pt, riquadro 250 pt -> 125%.
        assertEquals(125f, place(5f).horizontalScaling, 0.01f)
    }

    @Test
    fun horizontalScalingClampedToFiveHundred() {
        // Testo larghissimo: 0.1 * 40 = 4 pt -> 6250%, limitato a 500.
        assertEquals(500f, place(0.1f).horizontalScaling, 0.01f)
    }

    @Test
    fun horizontalScalingClampedToTen() {
        // Testo enorme: 100 * 40 = 4000 pt -> 6.25%, limitato a 10.
        assertEquals(10f, place(100f).horizontalScaling, 0.01f)
    }

    @Test
    fun zeroTextWidthFallsBackToHundred() {
        assertEquals(100f, place(0f).horizontalScaling, 0.01f)
    }

    @Test
    fun fullPageBoxMapsToFullPage() {
        val p = OcrMapping.place(
            left = 0, top = 0, right = 1000, bottom = 2000,
            imageWidth = 1000, imageHeight = 2000,
            pageWidth = 500f, pageHeight = 1000f,
            textWidthAtSize1 = 1f,
        )
        assertEquals(0f, p.x, 0.01f)
        assertEquals(500f, p.width, 0.01f)
        assertEquals(800f, p.fontSize, 0.01f)
        // y = 1000 - 1000 + 1000 * 0.2 = 200.
        assertEquals(200f, p.y, 0.01f)
    }
}
