package it.lorefice.fabscan.core

import kotlin.math.roundToLong

object CompressionEstimate {
    fun factor(level: CompressionLevel): Double = when (level) {
        CompressionLevel.LEGGERA -> 0.6
        CompressionLevel.MEDIA -> 0.35
        CompressionLevel.FORTE -> 0.2
    }

    /**
     * Stima grezza del peso dopo la compressione: dimensione attuale × fattore del livello.
     * Null quando il PDF è quasi solo testo (meno di un quarto delle pagine con immagini):
     * in quel caso la compressione delle immagini non cambia quasi nulla.
     */
    fun estimatedBytes(
        currentBytes: Long,
        pageCount: Int,
        imagePages: Int,
        level: CompressionLevel,
    ): Long? {
        if (currentBytes <= 0 || pageCount <= 0 || imagePages <= 0) return null
        if (imagePages * 4 < pageCount) return null
        return (currentBytes * factor(level)).roundToLong().coerceAtLeast(1)
    }
}
