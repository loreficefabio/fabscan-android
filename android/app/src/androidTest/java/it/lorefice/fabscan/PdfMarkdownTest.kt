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
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import it.lorefice.fabscan.android.PdfMarkdown
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class PdfMarkdownTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var workDir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        workDir = File(context.cacheDir, "md-test-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun makeTextPdf(): File {
        val file = File(workDir, "text-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.beginText()
                cs.setFont(PDType1Font.HELVETICA_BOLD, 28f)
                cs.newLineAtOffset(72f, 720f)
                cs.showText("Titolo Grande")
                cs.endText()
                val body = listOf(
                    "Questo è un paragrafo",
                    "di prova per il test",
                    "del convertitore markdown",
                    "di FabScan.",
                )
                body.forEachIndexed { i, text ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 11f)
                    cs.newLineAtOffset(72f, 660f - i * 14f)
                    cs.showText(text)
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun makeScanPdf(): File {
        val file = File(workDir, "scan-${UUID.randomUUID()}.pdf")
        val bitmap = Bitmap.createBitmap(1200, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 120f
        }
        Canvas(bitmap).drawText("FABSCAN PROVA 123", 60f, 250f, paint)
        try {
            PDDocument().use { doc ->
                val pageW = PDRectangle.A4.width
                val pageH = pageW * bitmap.height / bitmap.width
                val page = PDPage(PDRectangle(pageW, pageH))
                doc.addPage(page)
                val image = JPEGFactory.createFromImage(doc, bitmap, 0.9f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(image, 0f, 0f, pageW, pageH)
                }
                doc.save(file)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    @Test
    fun textPdfBecomesMarkdownWithHeadingAndParagraph() = runBlocking {
        val md = PdfMarkdown.extract(makeTextPdf())
        assertTrue("atteso inizio con '# ', trovato: $md", md.startsWith("# "))
        assertTrue(md.contains("Titolo Grande"))
        assertTrue(md.contains("Questo è un paragrafo di prova"))
    }

    @Test
    fun scannedPdfFallsBackToOcr() = runBlocking {
        val md = PdfMarkdown.extract(makeScanPdf())
        assertTrue("atteso FABSCAN, trovato: $md", md.contains("FABSCAN"))
    }
}
