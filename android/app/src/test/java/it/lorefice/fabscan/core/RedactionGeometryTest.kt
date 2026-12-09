package it.lorefice.fabscan.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RedactionGeometryTest {
    @Test
    fun noRotationKeepsTheRectangle() {
        val r = RedactionGeometry.shownToPage(10f, 20f, 30f, 40f, 0, 200f, 300f)
        assertArrayEquals(floatArrayOf(10f, 20f, 40f, 60f), r, 0.001f)
    }

    @Test
    fun rotation90MapsToOriginalPageSpace() {
        // punto (x, y) mostrato -> (pageW - y, x)
        val r = RedactionGeometry.shownToPage(10f, 20f, 30f, 40f, 90, 200f, 300f)
        assertArrayEquals(floatArrayOf(140f, 10f, 180f, 40f), r, 0.001f)
    }

    @Test
    fun rotation180MapsToOriginalPageSpace() {
        val r = RedactionGeometry.shownToPage(10f, 20f, 30f, 40f, 180, 200f, 300f)
        assertArrayEquals(floatArrayOf(160f, 240f, 190f, 280f), r, 0.001f)
    }

    @Test
    fun rotation270MapsToOriginalPageSpace() {
        // punto (x, y) mostrato -> (y, pageH - x)
        val r = RedactionGeometry.shownToPage(10f, 20f, 30f, 40f, 270, 200f, 300f)
        assertArrayEquals(floatArrayOf(20f, 260f, 60f, 290f), r, 0.001f)
    }

    @Test
    fun overlappingRectanglesTouch() {
        assertTrue(RedactionGeometry.touches(floatArrayOf(0f, 0f, 10f, 10f), floatArrayOf(5f, 5f, 20f, 20f)))
    }

    @Test
    fun farRectanglesDoNotTouch() {
        assertFalse(RedactionGeometry.touches(floatArrayOf(0f, 0f, 10f, 10f), floatArrayOf(50f, 50f, 60f, 60f)))
    }

    @Test
    fun almostTouchingRectanglesCountAsTouching() {
        assertTrue(RedactionGeometry.touches(floatArrayOf(0f, 0f, 10f, 10f), floatArrayOf(10.5f, 0f, 20f, 10f)))
    }
}
