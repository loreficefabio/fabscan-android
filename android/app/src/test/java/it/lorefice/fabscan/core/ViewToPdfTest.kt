package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ViewToPdfTest {
    private fun mapping(
        rotation: Int = 0,
        scale: Float = 1f,
        offsetX: Float = 0f,
        offsetY: Float = 0f,
    ): ViewToPdf {
        // Pagina 600x800 pt; bitmap renderizzata alla stessa scala della pagina mostrata.
        val bmpW = if (rotation == 90 || rotation == 270) 800 else 600
        val bmpH = if (rotation == 90 || rotation == 270) 600 else 800
        return ViewToPdf(
            pageWidth = 600f, pageHeight = 800f, rotation = rotation,
            bitmapWidth = bmpW, bitmapHeight = bmpH,
            scale = scale, offsetX = offsetX, offsetY = offsetY,
        )
    }

    @Test
    fun viewTopLeftMapsToPdfTopLeft() {
        val p = mapping().viewToPdf(100f, 100f)
        assertEquals(100f, p.x, 0.01f)
        assertEquals(700f, p.y, 0.01f)
    }

    @Test
    fun pdfToViewIsTheInverse() {
        val v = mapping().pdfToView(100f, 700f)
        assertEquals(100f, v.x, 0.01f)
        assertEquals(100f, v.y, 0.01f)
    }

    @Test
    fun zoomAndPanAreUndone() {
        val p = mapping(scale = 2f, offsetX = 50f, offsetY = 30f).viewToPdf(250f, 230f)
        assertEquals(100f, p.x, 0.01f)
        assertEquals(700f, p.y, 0.01f)
    }

    @Test
    fun rotation90SwapsDisplayDimensions() {
        val m = mapping(rotation = 90)
        assertEquals(800f, m.displayWidth, 0.01f)
        assertEquals(600f, m.displayHeight, 0.01f)
        val p = m.viewToPdf(100f, 100f)
        assertEquals(100f, p.x, 0.01f)
        assertEquals(500f, p.y, 0.01f)
    }

    @Test
    fun rotation90RoundTripWithZoom() {
        val m = mapping(rotation = 90, scale = 1.5f, offsetX = 20f, offsetY = 10f)
        val p = m.viewToPdf(320f, 160f)
        assertEquals(200f, p.x, 0.01f)
        assertEquals(500f, p.y, 0.01f)
        val v = m.pdfToView(200f, 500f)
        assertEquals(320f, v.x, 0.01f)
        assertEquals(160f, v.y, 0.01f)
    }

    @Test
    fun rotation180KeepsDisplayDimensions() {
        val m = mapping(rotation = 180)
        assertEquals(600f, m.displayWidth, 0.01f)
        assertEquals(800f, m.displayHeight, 0.01f)
        val p = m.viewToPdf(100f, 100f)
        assertEquals(100f, p.x, 0.01f)
        assertEquals(700f, p.y, 0.01f)
    }

    @Test
    fun rotation270BottomRightCorner() {
        val m = mapping(rotation = 270)
        assertEquals(800f, m.displayWidth, 0.01f)
        assertEquals(600f, m.displayHeight, 0.01f)
        val p = m.viewToPdf(800f, 600f)
        assertEquals(800f, p.x, 0.01f)
        assertEquals(0f, p.y, 0.01f)
    }

    @Test
    fun viewOriginIsPdfTopLeft() {
        val p = mapping().viewToPdf(0f, 0f)
        assertEquals(0f, p.x, 0.01f)
        assertEquals(800f, p.y, 0.01f)
    }

    @Test
    fun viewRectBecomesBottomLeftRect() {
        val r = mapping().viewRectToPdf(100f, 100f, 300f, 200f)
        assertEquals(100f, r.x, 0.01f)
        assertEquals(600f, r.y, 0.01f)
        assertEquals(200f, r.width, 0.01f)
        assertEquals(100f, r.height, 0.01f)
    }

    @Test
    fun viewRectWithInvertedCornersIsNormalized() {
        val r = mapping().viewRectToPdf(300f, 200f, 100f, 100f)
        assertEquals(100f, r.x, 0.01f)
        assertEquals(600f, r.y, 0.01f)
        assertEquals(200f, r.width, 0.01f)
        assertEquals(100f, r.height, 0.01f)
    }

    @Test
    fun viewRectWithRotationAndZoom() {
        val r = mapping(rotation = 90, scale = 2f).viewRectToPdf(200f, 100f, 600f, 300f)
        assertEquals(100f, r.x, 0.01f)
        assertEquals(450f, r.y, 0.01f)
        assertEquals(200f, r.width, 0.01f)
        assertEquals(100f, r.height, 0.01f)
    }

    @Test
    fun rejectsInvalidRotation() {
        assertThrows(IllegalArgumentException::class.java) { mapping(rotation = 45) }
    }
}
