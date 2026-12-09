package it.lorefice.fabscan.core

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object ImageOps {
    fun grey(argb: IntArray): IntArray = IntArray(argb.size) { i ->
        val p = argb[i]
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        val v = (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
        (0xFF shl 24) or (v shl 16) or (v shl 8) or v
    }

    /** Soglia di default del bianco e nero: un pixel è nero se è più scuro del 15% rispetto alla media attorno a lui. */
    const val DEFAULT_K = 0.15

    /** Sensibilità del bianco e nero da cursore "Più scuro" (da -100 a +100): più alto = tratto più deciso. */
    fun kFromDarkness(darkness: Int): Double = DEFAULT_K - darkness.coerceIn(-100, 100) * 0.001

    /**
     * Bianco e nero con soglia adattiva locale. Il calcolo procede a strisce di righe: la memoria usata
     * non dipende dall'altezza della pagina (una ricevuta lunga pesa quanto un foglio A4).
     */
    fun bw(argb: IntArray, w: Int, h: Int, window: Int = 0, k: Double = DEFAULT_K, bandRows: Int = 0): IntArray {
        val out = IntArray(w * h)
        bwBands(argb, w, h, window, k, bandRows) { y, x, black ->
            out[y * w + x] = if (black) 0xFF000000.toInt() else 0xFFFFFFFF.toInt()
        }
        return out
    }

    /**
     * Come [bw] ma restituisce direttamente i pixel a 1 bit (8 per byte, righe allineate al byte,
     * bit 1 = bianco, bit 0 = nero) come li vuole un PDF con immagine monocromatica.
     */
    fun bwPacked(argb: IntArray, w: Int, h: Int, window: Int = 0, k: Double = DEFAULT_K, bandRows: Int = 0): ByteArray {
        val stride = (w + 7) / 8
        val out = ByteArray(stride * h)
        bwBands(argb, w, h, window, k, bandRows) { y, x, black ->
            if (!black) {
                val i = y * stride + (x ushr 3)
                out[i] = (out[i].toInt() or (0x80 ushr (x and 7))).toByte()
            }
        }
        return out
    }

    private inline fun bwBands(
        argb: IntArray,
        w: Int,
        h: Int,
        window: Int,
        k: Double,
        bandRows: Int,
        emit: (y: Int, x: Int, black: Boolean) -> Unit,
    ) {
        var win = if (window <= 0) max(15, w / 16) else window
        if (win % 2 == 0) win++
        val half = win / 2
        val stride = w + 1
        val rows = if (bandRows > 0) bandRows else max(32, 1_000_000 / stride)
        val integral = LongArray(stride * (min(h, rows + 2 * half) + 1))

        var by0 = 0
        while (by0 < h) {
            val by1 = min(h, by0 + rows)
            val r0 = max(0, by0 - half)
            val r1 = min(h - 1, by1 - 1 + half)
            val bandH = r1 - r0 + 1
            java.util.Arrays.fill(integral, 0, stride * (bandH + 1), 0L)
            for (ry in 0 until bandH) {
                var rowSum = 0L
                val base = (r0 + ry) * w
                for (x in 0 until w) {
                    rowSum += luminance(argb[base + x])
                    integral[(ry + 1) * stride + (x + 1)] = integral[ry * stride + (x + 1)] + rowSum
                }
            }
            for (y in by0 until by1) {
                val y0 = max(0, y - half) - r0
                val y1 = min(h - 1, y + half) - r0
                for (x in 0 until w) {
                    val x0 = max(0, x - half)
                    val x1 = min(w - 1, x + half)
                    val area = (x1 - x0 + 1).toLong() * (y1 - y0 + 1)
                    val sum = integral[(y1 + 1) * stride + (x1 + 1)] -
                        integral[y0 * stride + (x1 + 1)] -
                        integral[(y1 + 1) * stride + x0] +
                        integral[y0 * stride + x0]
                    val m = sum.toDouble() / area
                    emit(y, x, luminance(argb[y * w + x]) < m * (1 - k))
                }
            }
            by0 = by1
        }
    }

    private fun luminance(p: Int): Int {
        val r = (p ushr 16) and 0xFF
        val g = (p ushr 8) and 0xFF
        val b = p and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).roundToInt()
    }

    /** Luminosità e contrasto (da -100 a +100) applicati a ogni canale con una tabella: veloce su pagine grandi. */
    fun adjust(argb: IntArray, brightness: Int, contrast: Int): IntArray {
        if (brightness == 0 && contrast == 0) return argb
        val b = brightness.coerceIn(-100, 100) * 0.8
        val c = contrast.coerceIn(-100, 100)
        val factor = if (c >= 0) 1.0 + c / 50.0 else 1.0 + c / 200.0
        val lut = IntArray(256) { v -> ((v - 128) * factor + 128 + b).roundToInt().coerceIn(0, 255) }
        return IntArray(argb.size) { i ->
            val p = argb[i]
            (p and 0xFF000000.toInt()) or
                (lut[(p ushr 16) and 0xFF] shl 16) or
                (lut[(p ushr 8) and 0xFF] shl 8) or
                lut[p and 0xFF]
        }
    }

    /**
     * "Colori migliorati": stima il colore della carta zona per zona (anche con luce non uniforme o ombre
     * leggere) e la porta a bianco, lasciando i colori e il testo com'erano. Pensato per fogli a colori.
     */
    fun enhance(argb: IntArray, w: Int, h: Int): IntArray {
        if (w <= 0 || h <= 0) return argb.copyOf()
        val bs = max(8, min(w, h) / 40)
        val gw = (w + bs - 1) / bs
        val gh = (h + bs - 1) / bs
        val bg = FloatArray(gw * gh)
        for (gy in 0 until gh) {
            for (gx in 0 until gw) {
                val x0 = gx * bs
                val y0 = gy * bs
                val x1 = min(w, x0 + bs)
                val y1 = min(h, y0 + bs)
                var sum = 0L
                var n = 0
                for (y in y0 until y1) for (x in x0 until x1) { sum += luminance(argb[y * w + x]); n++ }
                val mean = sum.toDouble() / n
                // Media della metà più chiara del blocco: il testo scuro non trascina giù la stima della carta.
                var bright = 0L
                var bn = 0
                for (y in y0 until y1) for (x in x0 until x1) {
                    val l = luminance(argb[y * w + x])
                    if (l >= mean) { bright += l; bn++ }
                }
                bg[gy * gw + gx] = if (bn > 0) (bright.toDouble() / bn).toFloat() else mean.toFloat()
            }
        }
        // Si leviga la stima della carta (due passate di media sui blocchi vicini) per evitare scalini visibili.
        var cur = bg
        repeat(2) {
            val next = FloatArray(gw * gh)
            for (gy in 0 until gh) for (gx in 0 until gw) {
                var s = 0f
                var c = 0
                for (dy in -1..1) for (dx in -1..1) {
                    val ny = gy + dy
                    val nx = gx + dx
                    if (ny in 0 until gh && nx in 0 until gw) { s += cur[ny * gw + nx]; c++ }
                }
                next[gy * gw + gx] = s / c
            }
            cur = next
        }
        val out = IntArray(argb.size)
        for (y in 0 until h) {
            val fy = ((y + 0.5f) / bs - 0.5f).coerceIn(0f, (gh - 1).toFloat())
            val gy0 = fy.toInt()
            val gy1 = min(gh - 1, gy0 + 1)
            val ty = fy - gy0
            for (x in 0 until w) {
                val fx = ((x + 0.5f) / bs - 0.5f).coerceIn(0f, (gw - 1).toFloat())
                val gx0 = fx.toInt()
                val gx1 = min(gw - 1, gx0 + 1)
                val tx = fx - gx0
                val top = cur[gy0 * gw + gx0] * (1 - tx) + cur[gy0 * gw + gx1] * tx
                val bot = cur[gy1 * gw + gx0] * (1 - tx) + cur[gy1 * gw + gx1] * tx
                val paper = top * (1 - ty) + bot * ty
                val gain = if (paper < 1f) 3f else (262f / paper).coerceIn(1f, 3f)
                val p = argb[y * w + x]
                val r = (((p ushr 16) and 0xFF) * gain).toInt().coerceAtMost(255)
                val g = (((p ushr 8) and 0xFF) * gain).toInt().coerceAtMost(255)
                val b = ((p and 0xFF) * gain).toInt().coerceAtMost(255)
                out[y * w + x] = (p and 0xFF000000.toInt()) or (r shl 16) or (g shl 8) or b
            }
        }
        return out
    }

    fun rotate(argb: IntArray, w: Int, h: Int, degrees: Int): Triple<IntArray, Int, Int> {
        val d = ((degrees % 360) + 360) % 360
        return when (d) {
            0 -> Triple(argb.copyOf(), w, h)
            90 -> {
                val out = IntArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        out[x * h + (h - 1 - y)] = argb[y * w + x]
                    }
                }
                Triple(out, h, w)
            }
            180 -> {
                val out = IntArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        out[(h - 1 - y) * w + (w - 1 - x)] = argb[y * w + x]
                    }
                }
                Triple(out, w, h)
            }
            270 -> {
                val out = IntArray(w * h)
                for (y in 0 until h) {
                    for (x in 0 until w) {
                        out[(w - 1 - x) * h + y] = argb[y * w + x]
                    }
                }
                Triple(out, h, w)
            }
            else -> throw IllegalArgumentException("Rotazione non supportata: $degrees")
        }
    }
}
