package it.lorefice.fabscan.core

import kotlinx.serialization.Serializable

@Serializable
enum class Filter { ORIGINAL, GREY, BW, COLOR }

@Serializable
enum class DocKind { SCAN, PDF }

@Serializable
data class Page(
    val id: String,
    val file: String,
    val rotation: Int = 0,
    val filter: Filter? = null
)

/**
 * Regolazioni del filtro, per tutto il documento (da -100 a +100, 0 = nessuna).
 * [brightness] e [contrast] valgono per Originale, Grigi e Colori; [darkness] solo per Bianco e nero
 * (più alto = tratto più scuro e deciso).
 */
@Serializable
data class Adjust(
    val brightness: Int = 0,
    val contrast: Int = 0,
    val darkness: Int = 0
) {
    val isNeutral: Boolean get() = brightness == 0 && contrast == 0 && darkness == 0
}

@Serializable
data class ScanDocument(
    val id: String,
    val name: String,
    val createdAt: Long,
    val updatedAt: Long,
    val filter: Filter = Filter.BW,
    val pages: List<Page>,
    val kind: DocKind = DocKind.SCAN,
    val pageCount: Int = 0,
    val adjust: Adjust = Adjust(),
    /** Se presente il documento è nel cestino da quel momento (millisecondi). */
    val deletedAt: Long? = null
)

/** Regole del cestino: i documenti eliminati restano recuperabili per [RETENTION_DAYS] giorni. */
object Trash {
    const val RETENTION_DAYS = 30
    private const val DAY_MS = 24L * 60 * 60 * 1000

    fun isExpired(doc: ScanDocument, now: Long): Boolean {
        val at = doc.deletedAt ?: return false
        return now - at >= RETENTION_DAYS * DAY_MS
    }

    /** Giorni che restano prima della cancellazione definitiva (da 0 a [RETENTION_DAYS]). */
    fun daysLeft(doc: ScanDocument, now: Long): Int {
        val at = doc.deletedAt ?: return RETENTION_DAYS
        val left = RETENTION_DAYS - ((now - at) / DAY_MS).toInt()
        return left.coerceIn(0, RETENTION_DAYS)
    }
}
