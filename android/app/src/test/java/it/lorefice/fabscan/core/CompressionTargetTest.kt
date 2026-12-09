package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CompressionTargetTest {
    // Pesi finti decrescenti per ogni passo, come farebbe un PDF reale.
    private val sizes = longArrayOf(9_000, 6_000, 4_000, 2_500, 1_500, 900, 500)

    private fun run(limit: Long): Pair<CompressionTarget.Outcome, List<Int>> {
        val tried = mutableListOf<Int>()
        val outcome = CompressionTarget.search(sizes.size, limit) { i -> tried.add(i); sizes[i] }
        return outcome to tried
    }

    @Test
    fun picksMostFaithfulStepUnderLimit() {
        val (outcome, _) = run(4_100)
        assertEquals(2, outcome.index)
        assertEquals(4_000L, outcome.size)
        assertTrue(outcome.fits)
    }

    @Test
    fun limitAboveEverythingPicksFirstStep() {
        val (outcome, _) = run(100_000)
        assertEquals(0, outcome.index)
        assertTrue(outcome.fits)
    }

    @Test
    fun unreachableLimitReturnsSmallestStepAndSaysSo() {
        val (outcome, tried) = run(100)
        assertEquals(sizes.size - 1, outcome.index)
        assertFalse(outcome.fits)
        assertEquals(1, tried.size)
    }

    @Test
    fun neverTriesMoreThanMaxTrials() {
        for (limit in sizes) {
            val (_, tried) = run(limit)
            assertTrue("prove: $tried", tried.size <= CompressionTarget.maxTrials(sizes.size))
        }
        assertEquals(4, CompressionTarget.maxTrials(7))
    }

    @Test
    fun ladderGoesFromFaithfulToLight() {
        val l = CompressionTarget.ladder
        for (i in 1 until l.size) {
            assertTrue(l[i].dpi <= l[i - 1].dpi)
            assertTrue(l[i].quality < l[i - 1].quality)
        }
    }

    @Test
    fun levelsKeepTheirOldSettings() {
        assertEquals(CompressionStep(110, 65), CompressionLevel.MEDIA.step)
    }
}
