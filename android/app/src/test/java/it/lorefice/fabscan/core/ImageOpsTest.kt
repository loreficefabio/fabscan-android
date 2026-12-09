package it.lorefice.fabscan.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class ImageOpsTest {
    private val black = 0xFF000000.toInt()
    private val white = 0xFFFFFFFF.toInt()

    private fun greyPixel(v: Int): Int = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    @Test
    fun greyOfPureRedIsLuminance76() {
        val out = ImageOps.grey(intArrayOf(0xFFFF0000.toInt()))
        assertEquals(1, out.size)
        val p = out[0]
        assertEquals(0xFF, (p ushr 24) and 0xFF)
        for (shift in intArrayOf(16, 8, 0)) {
            val channel = (p ushr shift) and 0xFF
            assertTrue("canale $shift: atteso 0x4C ±1, trovato $channel", abs(channel - 0x4C) <= 1)
        }
    }

    @Test
    fun bwSeparatesGradientBackgroundFromBlackLines() {
        val w = 400
        val h = 300
        val argb = IntArray(w * h)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val v = if (y % 20 < 3) 0 else 255 - (135 * x) / (w - 1)
                argb[y * w + x] = greyPixel(v)
            }
        }

        val out = ImageOps.bw(argb, w, h)
        assertEquals(argb.size, out.size)

        var bgTotal = 0
        var bgWhite = 0
        var lineTotal = 0
        var lineBlack = 0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val p = out[y * w + x]
                if (y % 20 < 3) {
                    lineTotal++
                    if (p == black) lineBlack++
                } else {
                    bgTotal++
                    if (p == white) bgWhite++
                }
            }
        }
        assertTrue("sfondo bianco: $bgWhite/$bgTotal", bgWhite.toDouble() / bgTotal >= 0.98)
        assertTrue("linee nere: $lineBlack/$lineTotal", lineBlack.toDouble() / lineTotal >= 0.90)
    }

    @Test
    fun bwOutputContainsOnlyBlackAndWhite() {
        val w = 64
        val h = 48
        val argb = IntArray(w * h) { greyPixel((it * 7) % 256) }

        val out = ImageOps.bw(argb, w, h)

        assertTrue(out.all { it == black || it == white })
    }

    @Test
    fun rotate90ClockwiseMovesOriginToTopRight() {
        val w = 2
        val h = 3
        val pixels = IntArray(w * h) { black or it }

        val (rotated, newW, newH) = ImageOps.rotate(pixels, w, h, 90)

        assertEquals(3, newW)
        assertEquals(2, newH)
        assertEquals(pixels[0], rotated[0 * newW + 2])
        assertEquals(pixels[h * w - 1], rotated[1 * newW + 0])
    }

    @Test
    fun rotate0ReturnsSamePixels() {
        val w = 2
        val h = 3
        val pixels = IntArray(w * h) { black or it }

        val (rotated, newW, newH) = ImageOps.rotate(pixels, w, h, 0)

        assertEquals(w, newW)
        assertEquals(h, newH)
        assertArrayEquals(pixels, rotated)
    }

    @Test
    fun rotate180TwiceRestoresOriginal() {
        val w = 2
        val h = 3
        val pixels = IntArray(w * h) { black or it }

        val (once, w1, h1) = ImageOps.rotate(pixels, w, h, 180)
        val (twice, w2, h2) = ImageOps.rotate(once, w1, h1, 180)

        assertEquals(w, w2)
        assertEquals(h, h2)
        assertArrayEquals(pixels, twice)
    }
}
