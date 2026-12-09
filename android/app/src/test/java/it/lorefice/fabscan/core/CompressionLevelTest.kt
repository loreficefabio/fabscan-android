package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Test

class CompressionLevelTest {
    @Test
    fun levelsHaveExpectedDpiAndQuality() {
        assertEquals(150, CompressionLevel.LEGGERA.dpi)
        assertEquals(80, CompressionLevel.LEGGERA.quality)
        assertEquals(110, CompressionLevel.MEDIA.dpi)
        assertEquals(65, CompressionLevel.MEDIA.quality)
        assertEquals(80, CompressionLevel.FORTE.dpi)
        assertEquals(50, CompressionLevel.FORTE.quality)
    }

    @Test
    fun targetPixelsDownscalesBigSquareImageOnA4() {
        val (w, h) = CompressionLevel.LEGGERA.targetPixels(595.28f, 841.89f, 2000, 2000)
        assertEquals(1240, w)
        assertEquals(1240, h)
    }

    @Test
    fun targetPixelsKeepsAspectRatio() {
        val (w, h) = CompressionLevel.MEDIA.targetPixels(595.28f, 841.89f, 3000, 1000)
        assertEquals(909, w)
        assertEquals(303, h)
    }

    @Test
    fun targetPixelsForteLevel() {
        val (w, h) = CompressionLevel.FORTE.targetPixels(595.28f, 841.89f, 2000, 2000)
        assertEquals(661, w)
        assertEquals(661, h)
    }

    @Test
    fun targetPixelsNeverUpscales() {
        assertEquals(Pair(500, 700), CompressionLevel.LEGGERA.targetPixels(595.28f, 841.89f, 500, 700))
    }

    // Le immagini enormi non vanno mai caricate intere in memoria: si legge già ridotta di una potenza di 2.
    @Test
    fun subsamplingKeepsDecodedImageAtLeastTargetSize() {
        assertEquals(1, CompressionLevel.subsampling(1200, 1600, 1000, 1300))
        assertEquals(4, CompressionLevel.subsampling(8000, 8000, 1500, 1500))
        assertEquals(16, CompressionLevel.subsampling(40000, 40000, 1500, 1500))
    }

    @Test
    fun hugeImagesAreSkipped() {
        assertEquals(false, CompressionLevel.isDecodable(20000, 20000, 4))
        assertEquals(true, CompressionLevel.isDecodable(20000, 20000, 8))
        assertEquals(false, CompressionLevel.isDecodable(0, 100, 1))
    }

    @Test
    fun targetPixelsAtExactResolutionStayUnchanged() {
        assertEquals(Pair(1240, 1754), CompressionLevel.LEGGERA.targetPixels(595.28f, 841.89f, 1240, 1754))
    }
}
