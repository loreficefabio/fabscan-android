package it.lorefice.fabscan.android

import android.graphics.Bitmap
import it.lorefice.fabscan.core.PdfPoint
import java.util.UUID

// Coordinate in punti nello spazio della pagina COME MOSTRATA (rotazione applicata),
// origine in basso a sinistra: vedi ViewToPdf. applyEdits le trasforma nello spazio
// pagina originale tenendo conto di /Rotate.
sealed class Ann {
    abstract val id: String
}

data class TextAnn(
    val text: String,
    val x: Float,
    val y: Float,
    val size: Float,
    val color: Int,
    override val id: String = UUID.randomUUID().toString(),
) : Ann()

data class InkAnn(
    val points: List<PdfPoint>,
    val width: Float,
    val color: Int,
    val highlighter: Boolean,
    override val id: String = UUID.randomUUID().toString(),
) : Ann()

data class RectAnn(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    override val id: String = UUID.randomUUID().toString(),
) : Ann()

data class ImageAnn(
    val bitmap: Bitmap,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    override val id: String = UUID.randomUUID().toString(),
) : Ann()

data class SignatureAnn(
    val bitmap: Bitmap,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    override val id: String = UUID.randomUUID().toString(),
) : Ann()
