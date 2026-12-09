package it.lorefice.fabscan.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Documenti da mettere su un foglio A4 a dimensione reale: tessere di formato "carta di credito"
 * (ID-1, 85,6 × 54 mm) e passaporto (pagina dei dati, ID-3, 125 × 88 mm).
 */
enum class IdCardType(val label: String, val widthMm: Double = 85.6, val heightMm: Double = 54.0) {
    CARTA_IDENTITA("Carta d'identità"),
    TESSERA_SANITARIA("Tessera sanitaria"),
    PATENTE("Patente"),
    ALTRO("Altra tessera"),
    PASSAPORTO("Passaporto", 125.0, 88.0),
}

enum class IdCardSize(val label: String, val scale: Double) {
    REALE("Dimensione reale", 1.0),
    GRANDE("Ingrandita", 1.5),
}

object IdCardLayout {
    const val CARD_WIDTH_MM = 85.6
    const val CARD_HEIGHT_MM = 54.0
    const val A4_WIDTH_MM = 210.0
    const val A4_HEIGHT_MM = 297.0
    private const val GAP_MM = 14.0

    data class Box(val x: Int, val y: Int, val w: Int, val h: Int)

    fun mmToPx(mm: Double, dpi: Int): Int = (mm / 25.4 * dpi).roundToInt()

    fun pagePx(dpi: Int): Pair<Int, Int> = mmToPx(A4_WIDTH_MM, dpi) to mmToPx(A4_HEIGHT_MM, dpi)

    /**
     * Riquadri di fronte (e retro) sulla pagina A4: centrati in orizzontale, uno sopra l'altro, nella metà
     * alta del foglio (come una fotocopia di documento). Senza retro c'è solo il riquadro del fronte.
     */
    fun boxes(dpi: Int, size: IdCardSize, hasBack: Boolean, type: IdCardType = IdCardType.CARTA_IDENTITA): List<Box> {
        val (pageW, pageH) = pagePx(dpi)
        val cw = mmToPx(type.widthMm * size.scale, dpi)
        val ch = mmToPx(type.heightMm * size.scale, dpi)
        val gap = mmToPx(GAP_MM, dpi)
        val groupH = if (hasBack) ch * 2 + gap else ch
        val x = (pageW - cw) / 2
        val top = max(0, min(max(mmToPx(20.0, dpi), ((pageH - groupH) * 0.30).roundToInt()), pageH - groupH))
        val front = Box(x, top, cw, ch)
        return if (hasBack) listOf(front, Box(x, top + ch + gap, cw, ch)) else listOf(front)
    }

    /** Rettangolo con le proporzioni dell'immagine, il più grande possibile dentro [box] e centrato. */
    fun fit(imgW: Int, imgH: Int, box: Box): Box {
        if (imgW <= 0 || imgH <= 0) return box
        val scale = min(box.w.toDouble() / imgW, box.h.toDouble() / imgH)
        val w = max(1, (imgW * scale).roundToInt())
        val h = max(1, (imgH * scale).roundToInt())
        return Box(box.x + (box.w - w) / 2, box.y + (box.h - h) / 2, w, h)
    }
}
