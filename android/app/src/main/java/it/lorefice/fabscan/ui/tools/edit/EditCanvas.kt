package it.lorefice.fabscan.ui.tools.edit

import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import it.lorefice.fabscan.android.Ann
import it.lorefice.fabscan.android.ImageAnn
import it.lorefice.fabscan.android.InkAnn
import it.lorefice.fabscan.android.PdfText
import it.lorefice.fabscan.android.RectAnn
import it.lorefice.fabscan.android.SignatureAnn
import it.lorefice.fabscan.android.TextAnn
import it.lorefice.fabscan.core.PdfPoint
import it.lorefice.fabscan.core.ViewToPdf
import kotlin.math.roundToInt

internal fun annViewBounds(
    ann: Ann,
    m: ViewToPdf,
    pxPerPt: Float,
    measurer: TextMeasurer,
    density: Density,
): Rect? = when (ann) {
    is TextAnn -> {
        val layout = measurer.measure(
            AnnotatedString(ann.text),
            TextStyle(
                color = Color(ann.color),
                fontSize = with(density) { (ann.size * pxPerPt).toSp() },
                fontFamily = FontFamily.SansSerif,
            ),
        )
        val v = m.pdfToView(ann.x, ann.y)
        val top = v.y - layout.firstBaseline
        Rect(v.x, top, v.x + layout.size.width, top + layout.size.height)
    }
    is InkAnn -> {
        if (ann.points.size < 2) null else {
            val pad = ann.width * pxPerPt / 2f + 4f
            var left = Float.MAX_VALUE
            var top = Float.MAX_VALUE
            var right = -Float.MAX_VALUE
            var bottom = -Float.MAX_VALUE
            ann.points.forEach { pt ->
                val v = m.pdfToView(pt.x, pt.y)
                left = minOf(left, v.x)
                top = minOf(top, v.y)
                right = maxOf(right, v.x)
                bottom = maxOf(bottom, v.y)
            }
            Rect(left - pad, top - pad, right + pad, bottom + pad)
        }
    }
    is RectAnn -> boxBounds(ann.x, ann.y, ann.width, ann.height, m, pxPerPt)
    is ImageAnn -> boxBounds(ann.x, ann.y, ann.width, ann.height, m, pxPerPt)
    is SignatureAnn -> boxBounds(ann.x, ann.y, ann.width, ann.height, m, pxPerPt)
}

private fun boxBounds(x: Float, y: Float, w: Float, h: Float, m: ViewToPdf, pxPerPt: Float): Rect {
    val tl = m.pdfToView(x, y + h)
    return Rect(tl.x, tl.y, tl.x + w * pxPerPt, tl.y + h * pxPerPt)
}

internal fun DrawScope.drawAnn(
    ann: Ann,
    m: ViewToPdf,
    pxPerPt: Float,
    measurer: TextMeasurer,
    density: Density,
) {
    when (ann) {
        is TextAnn -> {
            val layout = measurer.measure(
                AnnotatedString(ann.text),
                TextStyle(
                    color = Color(ann.color),
                    fontSize = with(density) { (ann.size * pxPerPt).toSp() },
                    fontFamily = FontFamily.SansSerif,
                ),
            )
            val v = m.pdfToView(ann.x, ann.y)
            drawText(layout, topLeft = Offset(v.x, v.y - layout.firstBaseline))
        }
        is InkAnn -> drawInk(ann.points, ann.width, ann.color, ann.highlighter, m, pxPerPt)
        is RectAnn -> {
            val tl = m.pdfToView(ann.x, ann.y + ann.height)
            drawRect(Color.White, topLeft = Offset(tl.x, tl.y), size = Size(ann.width * pxPerPt, ann.height * pxPerPt))
        }
        is ImageAnn -> drawBitmapBox(ann.bitmap, ann.x, ann.y, ann.width, ann.height, m, pxPerPt)
        is SignatureAnn -> drawBitmapBox(ann.bitmap, ann.x, ann.y, ann.width, ann.height, m, pxPerPt)
    }
}

internal fun DrawScope.drawInk(
    points: List<PdfPoint>,
    width: Float,
    color: Int,
    highlighter: Boolean,
    m: ViewToPdf,
    pxPerPt: Float,
) {
    if (points.size < 2) return
    val path = Path()
    points.forEachIndexed { i, pt ->
        val v = m.pdfToView(pt.x, pt.y)
        if (i == 0) path.moveTo(v.x, v.y) else path.lineTo(v.x, v.y)
    }
    drawPath(
        path,
        Color(color).copy(alpha = if (highlighter) 0.4f else 1f),
        style = Stroke(width * pxPerPt, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawBitmapBox(
    bitmap: Bitmap,
    x: Float,
    y: Float,
    w: Float,
    h: Float,
    m: ViewToPdf,
    pxPerPt: Float,
) {
    if (bitmap.isRecycled) return
    val tl = m.pdfToView(x, y + h)
    drawImage(
        bitmap.asImageBitmap(),
        dstOffset = IntOffset(tl.x.roundToInt(), tl.y.roundToInt()),
        dstSize = IntSize(
            (w * pxPerPt).roundToInt().coerceAtLeast(1),
            (h * pxPerPt).roundToInt().coerceAtLeast(1),
        ),
    )
}

internal fun DrawScope.drawSelection(bounds: Rect, color: Color, handleRadius: Float) {
    drawRect(
        color,
        topLeft = Offset(bounds.left, bounds.top),
        size = Size(bounds.width, bounds.height),
        style = Stroke(2f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))),
    )
    drawCircle(color, radius = handleRadius, center = Offset(bounds.right, bounds.bottom))
}

internal fun movedAnn(ann: Ann, dx: Float, dy: Float): Ann = when (ann) {
    is TextAnn -> ann.copy(x = ann.x + dx, y = ann.y + dy)
    is InkAnn -> ann.copy(points = ann.points.map { PdfPoint(it.x + dx, it.y + dy) })
    is RectAnn -> ann.copy(x = ann.x + dx, y = ann.y + dy)
    is ImageAnn -> ann.copy(x = ann.x + dx, y = ann.y + dy)
    is SignatureAnn -> ann.copy(x = ann.x + dx, y = ann.y + dy)
}

internal fun resizedAnn(ann: Ann, p: PdfPoint): Ann = when (ann) {
    is TextAnn -> {
        val widthPt = PdfText.widthAtSize1(ann.text) * ann.size
        if (widthPt <= 0f) ann
        else ann.copy(size = (ann.size * (p.x - ann.x) / widthPt).coerceIn(4f, 200f))
    }
    is RectAnn -> ann.copy(
        width = (p.x - ann.x).coerceAtLeast(5f),
        height = (p.y - ann.y).coerceAtLeast(5f),
    )
    is ImageAnn -> {
        val w = (p.x - ann.x).coerceAtLeast(10f)
        ann.copy(width = w, height = w * ann.bitmap.height / ann.bitmap.width)
    }
    is SignatureAnn -> {
        val w = (p.x - ann.x).coerceAtLeast(10f)
        ann.copy(width = w, height = w * ann.bitmap.height / ann.bitmap.width)
    }
    is InkAnn -> ann
}
