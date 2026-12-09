package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PageRangesTest {
    @Test
    fun parseMixedRangesAndOpenEnd() {
        assertEquals(listOf(0..2, 4..4, 8..9), PageRanges.parse("1-3, 5, 9-", 10))
    }

    @Test
    fun parseToleratesSpaces() {
        assertEquals(listOf(1..1, 3..5), PageRanges.parse(" 2 , 4 - 6 ", 10))
    }

    @Test
    fun parseKeepsOrder() {
        assertEquals(listOf(2..2, 0..1), PageRanges.parse("3, 1-2", 5))
    }

    @Test
    fun parseAllowsOverlaps() {
        assertEquals(listOf(0..1, 1..2), PageRanges.parse("1-2, 2-3", 5))
    }

    @Test
    fun parseSinglePage() {
        assertEquals(listOf(6..6), PageRanges.parse("7", 10))
    }

    @Test
    fun parseOpenEndFromFirstPage() {
        assertEquals(listOf(0..3), PageRanges.parse("1-", 4))
    }

    @Test
    fun parseLastPage() {
        assertEquals(listOf(9..9), PageRanges.parse("10", 10))
    }

    @Test
    fun parsePageBeyondEnd() {
        val e = assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("12", 10) }
        assertEquals("Pagina 12 oltre la fine (il documento ha 10 pagine)", e.message)
    }

    @Test
    fun parseRangeEndBeyondEnd() {
        val e = assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("5-12", 10) }
        assertEquals("Pagina 12 oltre la fine (il documento ha 10 pagine)", e.message)
    }

    @Test
    fun parseReversedRange() {
        val e = assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("5-3", 10) }
        assertEquals("Intervallo non valido: 5-3", e.message)
    }

    @Test
    fun parseNonNumeric() {
        val e = assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("x", 10) }
        assertEquals("Testo non valido: x", e.message)
    }

    @Test
    fun parseNonNumericRangeEnd() {
        val e = assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("1-x", 10) }
        assertEquals("Testo non valido: 1-x", e.message)
    }

    @Test
    fun parseZeroPage() {
        assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("0", 10) }
    }

    @Test
    fun parseNegativePage() {
        assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("-3", 10) }
    }

    @Test
    fun parseBlankText() {
        assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("   ", 10) }
    }

    @Test
    fun parseEmptyPart() {
        assertThrows(IllegalArgumentException::class.java) { PageRanges.parse("1,,2", 10) }
    }

    @Test
    fun everyNChunksOfThree() {
        assertEquals(listOf(0..2, 3..5, 6..8, 9..9), PageRanges.everyN(10, 3))
    }

    @Test
    fun everyNOnePageEach() {
        assertEquals(listOf(0..0, 1..1, 2..2, 3..3), PageRanges.everyN(4, 1))
    }

    @Test
    fun everyNLargerThanDocument() {
        assertEquals(listOf(0..1), PageRanges.everyN(2, 5))
    }

    @Test
    fun everyNRejectsZero() {
        assertThrows(IllegalArgumentException::class.java) { PageRanges.everyN(10, 0) }
    }
}
