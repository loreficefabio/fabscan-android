package it.lorefice.fabscan.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class CompressionLevel(val dpi: Int, val quality: Int) {
    LEGGERA(150, 80),
    MEDIA(110, 65),
    FORTE(80, 50);

    val step: CompressionStep get() = CompressionStep(dpi, quality)

    fun targetPixels(widthPt: Float, heightPt: Float, imgW: Int, imgH: Int): Pair<Int, Int> =
        step.targetPixels(widthPt, heightPt, imgW, imgH)

    companion object {
        /** Oltre questo numero di pixel (dopo la riduzione in lettura) un'immagine non viene ricodificata. */
        const val MAX_DECODED_PIXELS = 12_000_000L

        /** Fattore di riduzione in lettura (potenza di 2) che resta comunque ≥ della dimensione finale. */
        fun subsampling(imgW: Int, imgH: Int, targetW: Int, targetH: Int): Int {
            var s = 1
            while (imgW / (s * 2) >= targetW && imgH / (s * 2) >= targetH && s < 1024) s *= 2
            return s
        }

        fun isDecodable(imgW: Int, imgH: Int, subsampling: Int): Boolean {
            if (imgW <= 0 || imgH <= 0 || subsampling <= 0) return false
            return (imgW.toLong() / subsampling) * (imgH.toLong() / subsampling) <= MAX_DECODED_PIXELS
        }
    }
}
