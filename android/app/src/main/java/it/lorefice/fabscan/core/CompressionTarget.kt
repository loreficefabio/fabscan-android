package it.lorefice.fabscan.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Una combinazione di risoluzione (dpi) e qualità JPEG per ricodificare le immagini di un PDF. */
data class CompressionStep(val dpi: Int, val quality: Int) {
    fun targetPixels(widthPt: Float, heightPt: Float, imgW: Int, imgH: Int): Pair<Int, Int> {
        val targetW = widthPt / 72f * dpi
        val targetH = heightPt / 72f * dpi
        val scale = min(1.0, min(targetW / imgW, targetH / imgH).toDouble())
        return max(1, (imgW * scale).roundToInt()) to max(1, (imgH * scale).roundToInt())
    }
}

/**
 * "Comprimi a una dimensione data": scala di passi dal più fedele al più leggero e ricerca del primo
 * che sta sotto il limite, con poche prove (ogni prova ricodifica tutto il PDF).
 */
object CompressionTarget {
    val ladder: List<CompressionStep> = listOf(
        CompressionStep(200, 85),
        CompressionStep(150, 80),
        CompressionStep(120, 70),
        CompressionStep(100, 60),
        CompressionStep(80, 50),
        CompressionStep(65, 40),
        CompressionStep(50, 30),
    )

    /**
     * @param index passo scelto (0 = il più fedele)
     * @param fits vero se [size] sta sotto il limite; falso se nemmeno il passo più leggero basta
     * @param size peso ottenuto con quel passo
     */
    data class Outcome(val index: Int, val fits: Boolean, val size: Long)

    /** Numero massimo di prove per una scala di [steps] passi. */
    fun maxTrials(steps: Int = ladder.size): Int {
        var n = 1
        var span = steps
        while (span > 1) { span = (span + 1) / 2; n++ }
        return n
    }

    /**
     * Cerca il passo più fedele il cui peso [sizeAt] è al massimo [limit] byte. Si prova prima il passo più
     * leggero: se non basta, si dice subito che il limite non è raggiungibile.
     */
    fun search(steps: Int, limit: Long, sizeAt: (Int) -> Long): Outcome {
        require(steps > 0) { "Scala vuota" }
        val smallest = steps - 1
        val smallestSize = sizeAt(smallest)
        if (smallestSize > limit) return Outcome(smallest, false, smallestSize)
        var lo = 0
        var hi = smallest
        var best = Outcome(smallest, true, smallestSize)
        while (lo < hi) {
            val mid = (lo + hi) / 2
            val size = sizeAt(mid)
            if (size <= limit) {
                best = Outcome(mid, true, size)
                hi = mid
            } else {
                lo = mid + 1
            }
        }
        return best
    }
}
