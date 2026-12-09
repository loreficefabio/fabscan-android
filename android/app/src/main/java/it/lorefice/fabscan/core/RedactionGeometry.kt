package it.lorefice.fabscan.core

/**
 * Geometria dell'oscuramento: i riquadri sono nello spazio della pagina "come si vede" (già ruotata), le
 * annotazioni del PDF (note, timbri, campi compilati) nello spazio originale della pagina.
 * Serve a trovare le annotazioni che toccano un riquadro: vanno tolte prima di trasformare la pagina in
 * immagine, perché Android le disegna sopra il contenuto e il riquadro bianco non le coprirebbe.
 */
object RedactionGeometry {
    /** Rettangolo come [minX, minY, maxX, maxY]. */
    fun shownToPage(x: Float, y: Float, w: Float, h: Float, rotation: Int, pageW: Float, pageH: Float): FloatArray {
        val corners = listOf(x to y, x + w to y, x to y + h, x + w to y + h)
        val mapped = corners.map { (cx, cy) ->
            when (((rotation % 360) + 360) % 360) {
                90 -> (pageW - cy) to cx
                180 -> (pageW - cx) to (pageH - cy)
                270 -> cy to (pageH - cx)
                else -> cx to cy
            }
        }
        return floatArrayOf(
            mapped.minOf { it.first }, mapped.minOf { it.second },
            mapped.maxOf { it.first }, mapped.maxOf { it.second },
        )
    }

    /** Vero se i due rettangoli si toccano; [margin] allarga il primo per stare dalla parte della prudenza. */
    fun touches(a: FloatArray, b: FloatArray, margin: Float = 1f): Boolean =
        a[0] - margin <= b[2] && a[2] + margin >= b[0] && a[1] - margin <= b[3] && a[3] + margin >= b[1]
}
