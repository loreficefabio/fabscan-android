package it.lorefice.fabscan.core

import kotlin.math.max
import kotlin.math.roundToInt

object PageLayout {
    const val PAGE_WIDTH_PT = 595.28f

    fun pageSizePt(imgW: Int, imgH: Int): Pair<Float, Float> {
        val height = (PAGE_WIDTH_PT * imgH / imgW).coerceIn(1f, 14400f)
        return PAGE_WIDTH_PT to height
    }

    fun renderSizePx(imgW: Int, imgH: Int, dpi: Int = 200): Pair<Int, Int> {
        val newW = minOf(imgW, (8.27 * dpi).roundToInt())
        val newH = max(1, (imgH.toDouble() * newW / imgW).roundToInt())
        return newW to newH
    }
}
