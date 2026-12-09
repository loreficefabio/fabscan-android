package it.lorefice.fabscan.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class ImageOpsExtraTest {
    private fun grey(v: Int): Int = (0xFF shl 24) or (v shl 16) or (v shl 8) or v

    private fun noisyPage(w: Int, h: Int): IntArray {
        val rnd = Random(42)
        return IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val base = 230 - 60 * x / w
            grey(if (y % 17 < 3 && x % 5 < 3) rnd.nextInt(60) else base - rnd.nextInt(10))
        }
    }

    @Test
    fun bwBandsGiveSameResultWhateverTheBandHeight() {
        val w = 120
        val h = 157
        val page = noisyPage(w, h)
        val whole = ImageOps.bw(page, w, h, bandRows = 100_000)
        for (rows in intArrayOf(1, 7, 31, 64)) {
            assertArrayEquals("striscia da $rows righe", whole, ImageOps.bw(page, w, h, bandRows = rows))
        }
    }

    @Test
    fun bwPackedMatchesBw() {
        val w = 53 // non multiplo di 8: le righe vengono completate al byte
        val h = 41
        val page = noisyPage(w, h)
        val pixels = ImageOps.bw(page, w, h)
        val packed = ImageOps.bwPacked(page, w, h)
        val stride = (w + 7) / 8
        assertEquals(stride * h, packed.size)
        for (y in 0 until h) {
            for (x in 0 until w) {
                val white = (packed[y * stride + (x ushr 3)].toInt() and (0x80 ushr (x and 7))) != 0
                assertEquals("pixel $x,$y", pixels[y * w + x] == 0xFFFFFFFF.toInt(), white)
            }
        }
    }

    @Test
    fun darkerSettingBlackensMorePixels() {
        val w = 100
        val h = 100
        val page = IntArray(w * h) { grey(if (it % 7 == 0) 200 else 235) }
        fun blacks(darkness: Int) =
            ImageOps.bw(page, w, h, k = ImageOps.kFromDarkness(darkness)).count { it == 0xFF000000.toInt() }
        assertTrue(blacks(100) > blacks(0))
        assertTrue(blacks(0) >= blacks(-100))
    }

    @Test
    fun adjustWithZerosReturnsSamePixels() {
        val page = IntArray(10) { grey(it * 20) }
        assertArrayEquals(page, ImageOps.adjust(page, 0, 0))
    }

    @Test
    fun brightnessBrightensAndContrastSpreadsValues() {
        val mid = intArrayOf(grey(100), grey(160))
        val brighter = ImageOps.adjust(mid, 50, 0)
        assertTrue((brighter[0] and 0xFF) > 100)
        val contrasted = ImageOps.adjust(mid, 0, 60)
        assertTrue((contrasted[0] and 0xFF) < 100)
        assertTrue((contrasted[1] and 0xFF) > 160)
        // trasparenza intatta
        assertEquals(0xFF, (contrasted[0] ushr 24) and 0xFF)
    }

    @Test
    fun enhanceWhitensUnevenPaperAndKeepsDarkText() {
        val w = 200
        val h = 160
        // carta color crema con ombra a sinistra (da 150 a 225) e righe di testo scuro
        val page = IntArray(w * h) { i ->
            val x = i % w
            val y = i / w
            val shade = 150 + 75 * x / (w - 1)
            if (y % 20 in 8..10 && x in 20..170) grey(30)
            else (0xFF shl 24) or (shade shl 16) or ((shade - 8) shl 8) or (shade - 25)
        }
        val out = ImageOps.enhance(page, w, h)
        var paper = 0
        var paperWhite = 0
        var text = 0
        var textDark = 0
        for (y in 0 until h) for (x in 0 until w) {
            val p = out[y * w + x]
            val r = (p ushr 16) and 0xFF
            if (y % 20 in 8..10 && x in 20..170) {
                text++
                if (r < 110) textDark++
            } else if (y % 20 !in 6..12) {
                paper++
                if (r >= 235) paperWhite++
            }
        }
        assertTrue("carta schiarita: $paperWhite/$paper", paperWhite.toDouble() / paper >= 0.9)
        assertTrue("testo scuro: $textDark/$text", textDark.toDouble() / text >= 0.9)
    }

    @Test
    fun trashExpiresAfterRetention() {
        val day = 24L * 60 * 60 * 1000
        val doc = ScanDocument("a", "n", 0, 0, pages = emptyList(), deletedAt = 1_000)
        assertTrue(!Trash.isExpired(doc, 1_000 + 29 * day))
        assertTrue(Trash.isExpired(doc, 1_000 + 30 * day))
        assertEquals(30, Trash.daysLeft(doc, 1_000))
        assertEquals(1, Trash.daysLeft(doc, 1_000 + 29 * day))
        assertEquals(0, Trash.daysLeft(doc, 1_000 + 90 * day))
        assertTrue(!Trash.isExpired(doc.copy(deletedAt = null), Long.MAX_VALUE / 2))
    }
}
