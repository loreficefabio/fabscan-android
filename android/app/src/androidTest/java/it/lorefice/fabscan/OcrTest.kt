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
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.text.PDFTextStripper
import it.lorefice.fabscan.android.PdfTools
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class OcrTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var workDir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        workDir = File(context.cacheDir, "ocr-test-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun makeImagePdf(draw: (Canvas) -> Unit): File {
        val file = File(workDir, "img-${UUID.randomUUID()}.pdf")
        val bitmap = Bitmap.createBitmap(1200, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        draw(Canvas(bitmap))
        try {
            PDDocument().use { doc ->
                // Pagina con le stesse proporzioni dell'immagine: il testo non viene deformato.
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

    private fun makeTextImagePdf(): File = makeImagePdf { canvas ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 120f
        }
        canvas.drawText("FABSCAN PROVA 123", 60f, 250f, paint)
    }

    @Test
    fun ocrMakesImageTextSearchable() {
        val input = makeTextImagePdf()
        val out = PdfTools.ocr(context, input).file
        PDDocument.load(out).use { doc ->
            assertEquals(1, doc.numberOfPages)
            val text = PDFTextStripper().getText(doc)
            assertTrue("atteso FABSCAN nel testo, trovato: $text", text.contains("FABSCAN"))
        }
    }

    @Test
    fun ocrKeepsPageCount() {
        val input = File(workDir, "due-${UUID.randomUUID()}.pdf")
        val bitmap = Bitmap.createBitmap(1200, 400, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 120f
        }
        Canvas(bitmap).drawText("FABSCAN PROVA 123", 60f, 250f, paint)
        try {
            PDDocument().use { doc ->
                repeat(2) {
                    val pageW = PDRectangle.A4.width
                    val pageH = pageW * bitmap.height / bitmap.width
                    val page = PDPage(PDRectangle(pageW, pageH))
                    doc.addPage(page)
                    val image = JPEGFactory.createFromImage(doc, bitmap, 0.9f)
                    PDPageContentStream(doc, page).use { cs ->
                        cs.drawImage(image, 0f, 0f, pageW, pageH)
                    }
                }
                doc.save(input)
            }
        } finally {
            bitmap.recycle()
        }
        val out = PdfTools.ocr(context, input).file
        PDDocument.load(out).use { doc -> assertEquals(2, doc.numberOfPages) }
    }

    @Test
    fun ocrWithoutAnyTextFailsWithClearMessage() {
        val input = makeImagePdf { /* pagina vuota */ }
        val e = assertThrows(IllegalStateException::class.java) {
            PdfTools.ocr(context, input)
        }
        assertEquals("Nessun testo riconosciuto", e.message)
    }
}
