package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class IdCardLayoutTest {
    private val dpi = 200

    @Test
    fun a4At200DpiIs1654By2339() {
        assertEquals(1654 to 2339, IdCardLayout.pagePx(dpi))
    }

    @Test
    fun frontAndBackAreCentredStackedAndInsideThePage() {
        val (pw, ph) = IdCardLayout.pagePx(dpi)
        val boxes = IdCardLayout.boxes(dpi, IdCardSize.REALE, hasBack = true)
        assertEquals(2, boxes.size)
        val (front, back) = boxes
        assertTrue(abs((front.x + front.w / 2) - pw / 2) <= 1)
        assertEquals(front.x, back.x)
        assertTrue(back.y >= front.y + front.h)
        assertTrue(back.y + back.h <= ph)
        // 85,6 mm a 200 dpi sono circa 674 pixel
        assertTrue(abs(front.w - 674) <= 2)
    }

    @Test
    fun frontOnlyGivesOneBoxAndBigSizeIsLarger() {
        val real = IdCardLayout.boxes(dpi, IdCardSize.REALE, hasBack = false)
        val big = IdCardLayout.boxes(dpi, IdCardSize.GRANDE, hasBack = true)
        assertEquals(1, real.size)
        assertTrue(big[0].w > real[0].w)
        val (pw, ph) = IdCardLayout.pagePx(dpi)
        assertTrue(big[1].y + big[1].h <= ph && big[0].x + big[0].w <= pw)
    }

    @Test
    fun fitKeepsAspectAndStaysInsideBox() {
        val box = IdCardLayout.Box(100, 200, 600, 400)
        val wide = IdCardLayout.fit(3000, 1000, box)
        assertEquals(600, wide.w)
        assertEquals(200, wide.h)
        assertEquals(300, wide.y)
        val tall = IdCardLayout.fit(1000, 2000, box)
        assertEquals(400, tall.h)
        assertEquals(200, tall.w)
        assertEquals(300, tall.x)
    }

    @Test
    fun passportIsLargerThanACardAndFitsThePageInBothSizes() {
        val (pw, ph) = IdCardLayout.pagePx(dpi)
        val card = IdCardLayout.boxes(dpi, IdCardSize.REALE, hasBack = false)[0]
        for (size in IdCardSize.entries) {
            val passport = IdCardLayout.boxes(dpi, size, hasBack = false, type = IdCardType.PASSAPORTO)
            assertEquals(1, passport.size)
            val b = passport[0]
            assertTrue(b.x >= 0 && b.x + b.w <= pw && b.y >= 0 && b.y + b.h <= ph)
            assertTrue(b.w > card.w)
        }
        // 125 mm a 200 dpi sono circa 984 pixel
        val real = IdCardLayout.boxes(dpi, IdCardSize.REALE, hasBack = false, type = IdCardType.PASSAPORTO)[0]
        assertTrue(abs(real.w - 984) <= 2)
        assertEquals(88.0, IdCardType.PASSAPORTO.heightMm, 0.0)
    }

    @Test
    fun anyTypeWithBackStaysInsideThePage() {
        val (_, ph) = IdCardLayout.pagePx(dpi)
        for (type in IdCardType.entries) for (size in IdCardSize.entries) {
            IdCardLayout.boxes(dpi, size, hasBack = true, type = type).forEach {
                assertTrue("$type $size", it.y >= 0 && it.y + it.h <= ph)
            }
        }
    }
}
