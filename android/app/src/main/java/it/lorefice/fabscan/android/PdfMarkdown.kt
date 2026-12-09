package it.lorefice.fabscan.android

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import it.lorefice.fabscan.core.MarkdownBuilder
import it.lorefice.fabscan.core.TextLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

object PdfMarkdown {
    suspend fun extract(input: File, onProgress: (Int) -> Unit = {}): String =
        withContext(Dispatchers.IO) {
            val lines = mutableListOf<TextLine>()
            PdfTools.load(input).use { doc ->
                ParcelFileDescriptor.open(input, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        OcrSession().use { ocr ->
                            for (index in 0 until doc.numberOfPages) {
                                val pageLines = textLines(doc, index)
                                lines += pageLines.ifEmpty { ocrLines(renderer, index, ocr) }
                                onProgress(index + 1)
                            }
                        }
                    }
                }
            }
            MarkdownBuilder.build(lines)
        }

    private fun textLines(doc: PDDocument, index: Int): List<TextLine> {
        val fragments = mutableListOf<TextLine>()
        val stripper = object : PDFTextStripper() {
            override fun writeString(text: String, textPositions: MutableList<TextPosition>) {
                if (text.isBlank() || textPositions.isEmpty()) return
                val size = textPositions.map { it.fontSizeInPt }.average().toFloat()
                val bold = textPositions.any { it.font?.name?.contains("Bold", ignoreCase = true) == true }
                fragments.add(TextLine(text.trim(), size, bold, index, textPositions.first().yDirAdj))
            }
        }
        stripper.sortByPosition = true
        stripper.startPage = index + 1
        stripper.endPage = index + 1
        stripper.getText(doc)
        // Ricompone i frammenti della stessa riga visiva (cambi di font a metà riga).
        val merged = mutableListOf<TextLine>()
        for (fragment in fragments) {
            val last = merged.lastOrNull()
            if (last != null && abs(last.y - fragment.y) <= 2f) {
                val joiner = if (last.text.endsWith(" ")) "" else " "
                merged[merged.size - 1] = last.copy(
                    text = last.text + joiner + fragment.text,
                    fontSize = maxOf(last.fontSize, fragment.fontSize),
                    isBold = last.isBold || fragment.isBold,
                )
            } else {
                merged.add(fragment)
            }
        }
        return merged
    }

    private fun ocrLines(renderer: PdfRenderer, index: Int, ocr: OcrSession): List<TextLine> {
        renderer.openPage(index).use { page ->
            val scale = minOf(2500.0 / max(page.width, page.height), 300.0 / 72.0)
            val width = max(1, (page.width * scale).roundToInt())
            val height = max(1, (page.height * scale).roundToInt())
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.WHITE)
            try {
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val pageHeightPt = page.height.toFloat()
                return ocr.lines(bitmap).map { line ->
                    val box = line.box
                    val lineHeightPt = (box.bottom - box.top) * pageHeightPt / height
                    TextLine(
                        text = line.text,
                        fontSize = lineHeightPt * 0.8f,
                        isBold = false,
                        pageIndex = index,
                        y = box.top * pageHeightPt / height,
                    )
                }
            } finally {
                bitmap.recycle()
            }
        }
    }
}
