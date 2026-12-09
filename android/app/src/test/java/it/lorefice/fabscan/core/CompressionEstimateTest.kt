package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CompressionEstimateTest {
    @Test
    fun factorsMatchLevels() {
        assertEquals(0.6, CompressionEstimate.factor(CompressionLevel.LEGGERA), 0.0)
        assertEquals(0.35, CompressionEstimate.factor(CompressionLevel.MEDIA), 0.0)
        assertEquals(0.2, CompressionEstimate.factor(CompressionLevel.FORTE), 0.0)
    }

    @Test
    fun scannedDocumentEstimatesCurrentSizeTimesFactor() {
        val bytes = 2_000_000L
        assertEquals(
            1_200_000L,
            CompressionEstimate.estimatedBytes(bytes, 3, 3, CompressionLevel.LEGGERA),
        )
        assertEquals(
            700_000L,
            CompressionEstimate.estimatedBytes(bytes, 3, 3, CompressionLevel.MEDIA),
        )
        assertEquals(
            400_000L,
            CompressionEstimate.estimatedBytes(bytes, 3, 3, CompressionLevel.FORTE),
        )
    }

    @Test
    fun textOnlyDocumentHasNoEstimate() {
        CompressionLevel.entries.forEach { level ->
            assertNull(CompressionEstimate.estimatedBytes(500_000L, 8, 0, level))
        }
    }

    @Test
    fun fewImagePagesHaveNoEstimate() {
        assertNull(CompressionEstimate.estimatedBytes(500_000L, 8, 1, CompressionLevel.MEDIA))
    }

    @Test
    fun quarterOfPagesWithImagesStillEstimates() {
        assertEquals(
            175_000L,
            CompressionEstimate.estimatedBytes(500_000L, 8, 2, CompressionLevel.MEDIA),
        )
    }

    @Test
    fun invalidInputsHaveNoEstimate() {
        assertNull(CompressionEstimate.estimatedBytes(0L, 3, 3, CompressionLevel.MEDIA))
        assertNull(CompressionEstimate.estimatedBytes(-1L, 3, 3, CompressionLevel.MEDIA))
        assertNull(CompressionEstimate.estimatedBytes(1_000L, 0, 0, CompressionLevel.MEDIA))
    }

    @Test
    fun tinyFilesNeverEstimateZero() {
        assertEquals(2L, CompressionEstimate.estimatedBytes(10L, 1, 1, CompressionLevel.FORTE))
    }
}
