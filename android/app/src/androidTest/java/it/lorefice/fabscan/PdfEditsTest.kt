package it.lorefice.fabscan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.text.PDFTextStripper
import it.lorefice.fabscan.android.InkAnn
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.android.RectAnn
import it.lorefice.fabscan.android.SignatureAnn
import it.lorefice.fabscan.android.TextAnn
import it.lorefice.fabscan.core.PdfPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PdfEditsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var workDir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        workDir = File(context.cacheDir, "edits-test-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun makePdf(rotation: Int = 0): File {
        val file = File(workDir, "src-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            page.rotation = rotation
            doc.addPage(page)
            doc.save(file)
        }
        return file
    }

    private fun makeSignatureBitmap(): Bitmap {
        val bitmap = Bitmap.createBitmap(120, 60, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        Canvas(bitmap).drawLine(10f, 50f, 110f, 10f, paint)
        return bitmap
    }

    private fun textOf(file: File): String =
        PDDocument.load(file).use { PDFTextStripper().getText(it) }

    private fun contentLength(file: File): Int =
        PDDocument.load(file).use { doc ->
            var total = 0
            val streams = doc.getPage(0).contentStreams
            while (streams.hasNext()) {
                total += streams.next().createInputStream().use { it.readBytes().size }
            }
            total
        }

    @Test
    fun textAnnIsSearchable() {
        val input = makePdf()
        val edits = mapOf(0 to listOf(TextAnn("CIAO", 72f, 700f, 24f, Color.BLACK)))
        val out = PdfTools.applyEdits(workDir, input, edits)
        assertTrue(textOf(out).contains("CIAO"))
        assertFalse("l'originale non deve cambiare", textOf(input).contains("CIAO"))
    }

    @Test
    fun unsupportedCharactersBecomeQuestionMarks() {
        val input = makePdf()
        val edits = mapOf(0 to listOf(TextAnn("Città ✓", 72f, 700f, 24f, Color.BLACK)))
        val out = PdfTools.applyEdits(workDir, input, edits)
        val text = textOf(out)
        assertTrue(text.contains("Città"))
        assertTrue(text.contains("?"))
    }

    @Test
    fun signatureAddsImageToResources() {
        val input = makePdf()
        val bitmap = makeSignatureBitmap()
        try {
            val edits = mapOf(0 to listOf(SignatureAnn(bitmap, 100f, 100f, 240f, 120f)))
            val out = PdfTools.applyEdits(workDir, input, edits)
            PDDocument.load(out).use { doc ->
                val resources = doc.getPage(0).resources
                assertTrue(
                    resources.xObjectNames.toList().any { resources.isImageXObject(it) }
                )
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test
    fun whiteRectGrowsPageContent() {
        val input = makePdf()
        val before = contentLength(input)
        val edits = mapOf(0 to listOf(RectAnn(50f, 500f, 200f, 80f)))
        val out = PdfTools.applyEdits(workDir, input, edits)
        assertTrue(contentLength(out) > before)
    }

    @Test
    fun inkStrokeGrowsPageContent() {
        val input = makePdf()
        val before = contentLength(input)
        val stroke = InkAnn(
            points = listOf(PdfPoint(72f, 700f), PdfPoint(120f, 680f), PdfPoint(180f, 710f)),
            width = 4f,
            color = Color.BLUE,
            highlighter = false,
        )
        val out = PdfTools.applyEdits(workDir, input, mapOf(0 to listOf(stroke)))
        assertTrue(contentLength(out) > before)
    }

    @Test
    fun highlighterStrokeIsAccepted() {
        val input = makePdf()
        val stroke = InkAnn(
            points = listOf(PdfPoint(72f, 700f), PdfPoint(300f, 700f)),
            width = 18f,
            color = Color.YELLOW,
            highlighter = true,
        )
        val out = PdfTools.applyEdits(workDir, input, mapOf(0 to listOf(stroke)))
        PDDocument.load(out).use { doc -> assertEquals(1, doc.numberOfPages) }
    }

    @Test
    fun rotatedPageTextIsSearchable() {
        val input = makePdf(rotation = 90)
        // Coordinate nello spazio della pagina mostrata (800x600 pt dopo rotazione).
        val edits = mapOf(0 to listOf(TextAnn("CIAO", 100f, 100f, 24f, Color.BLACK)))
        val out = PdfTools.applyEdits(workDir, input, edits)
        assertTrue(textOf(out).contains("CIAO"))
        PDDocument.load(out).use { doc -> assertEquals(90, doc.getPage(0).rotation) }
    }

    @Test
    fun emptyEditsStillProduceValidCopy() {
        val input = makePdf()
        val out = PdfTools.applyEdits(workDir, input, emptyMap())
        PDDocument.load(out).use { doc -> assertEquals(1, doc.numberOfPages) }
    }
}
