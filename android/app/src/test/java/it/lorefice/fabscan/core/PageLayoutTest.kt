package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class PageLayoutTest {
    @Test
    fun pageSizePtKeepsA4Proportions() {
        val (w, h) = PageLayout.pageSizePt(1000, 1414)
        assertEquals(595.28f, w, 0.5f)
        assertEquals(841.7f, h, 0.5f)
    }

    @Test
    fun pageSizePtScalesTallImage() {
        assertEquals(5952.8f, PageLayout.pageSizePt(500, 5000).second, 0.5f)
    }

    @Test
    fun pageSizePtClampsHeightTo14400() {
        assertEquals(14400f, PageLayout.pageSizePt(100, 1_000_000).second, 0f)
    }

    @Test
    fun renderSizePxDownscalesToDpiWidth() {
        val (w, h) = PageLayout.renderSizePx(4000, 3000)
        assertEquals(1654, w)
        assertTrue("altezza attesa 1240 ±1, trovata $h", abs(h - 1240) <= 1)
    }

    @Test
    fun renderSizePxNeverUpscales() {
        assertEquals(Pair(800, 600), PageLayout.renderSizePx(800, 600))
    }
}
