package it.lorefice.fabscan

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.cos.COSStream
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDColor
import com.tom_roush.pdfbox.pdmodel.graphics.color.PDDeviceRGB
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAnnotationSquareCircle
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceDictionary
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceEntry
import com.tom_roush.pdfbox.pdmodel.interactive.annotation.PDAppearanceStream
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import com.tom_roush.pdfbox.text.PDFTextStripper
import it.lorefice.fabscan.android.PdfPasswordException
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.android.RectAnn
import it.lorefice.fabscan.core.CompressionStep
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

/** Prove sulle funzioni aggiunte nella versione 1.1: oscuramento vero, OCR che conserva l'originale, password, comprimi a passi. */
@RunWith(AndroidJUnit4::class)
class ToolsV3Test {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var workDir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        workDir = File(context.cacheDir, "v3-test-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun makeTextPdf(vararg pageTexts: String): File {
        val file = File(workDir, "text-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            for (text in pageTexts) {
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 24f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText(text)
                    cs.endText()
                }
            }
            doc.save(file)
        }
        return file
    }

    private fun makeImagePdf(text: String = "FABSCAN PROVA 123"): File {
        val file = File(workDir, "img-${UUID.randomUUID()}.pdf")
        val bitmap = Bitmap.createBitmap(1600, 500, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        Canvas(bitmap).drawText(text, 60f, 300f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = 150f
        })
        try {
            PDDocument().use { doc ->
                val w = PDRectangle.A4.width
                val h = w * bitmap.height / bitmap.width
                val page = PDPage(PDRectangle(w, h))
                doc.addPage(page)
                val image = JPEGFactory.createFromImage(doc, bitmap, 0.9f)
                PDPageContentStream(doc, page).use { it.drawImage(image, 0f, 0f, w, h) }
                doc.save(file)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private fun text(file: File): String = PDDocument.load(file).use { PDFTextStripper().getText(it) }

    private fun firstImageBytes(file: File): ByteArray = PDDocument.load(file).use { doc ->
        val res = doc.getPage(0).resources
        val image = res.xObjectNames.map { res.getXObject(it) }.filterIsInstance<PDImageXObject>().first()
        (image.cosObject as COSStream).createRawInputStream().use { it.readBytes() }
    }

    // ---- oscuramento vero

    @Test
    fun redactionRemovesCoveredTextFromTheFile() {
        val input = makeTextPdf("SEGRETO123 IBAN IT00")
        assertTrue(text(input).contains("SEGRETO123"))
        val out = PdfTools.applyEdits(workDir, input, mapOf(0 to listOf(RectAnn(60f, 690f, 400f, 40f))))
        assertFalse("il testo coperto è ancora nel file: ${text(out)}", text(out).contains("SEGRETO123"))
        PDDocument.load(out).use { doc ->
            assertEquals(1, doc.numberOfPages)
            val res = doc.getPage(0).resources
            assertTrue(res.xObjectNames.toList().any { res.isImageXObject(it) })
        }
    }

    @Test
    fun redactionAlsoHidesAnnotationsUnderTheBox() {
        // pagina con una nota/forma rossa (annotazione) nell'area che verrà oscurata
        val input = File(workDir, "annot-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            val square = PDAnnotationSquareCircle(PDAnnotationSquareCircle.SUB_TYPE_SQUARE)
            square.rectangle = PDRectangle(60f, 690f, 400f, 40f)
            val red = PDColor(floatArrayOf(1f, 0f, 0f), PDDeviceRGB.INSTANCE)
            square.color = red
            square.interiorColor = red
            square.isPrinted = true // la resa per stampa mostra solo le annotazioni stampabili (timbri, campi...)
            // aspetto esplicito (rettangolo rosso): senza, Android non disegna l'annotazione
            val appearance = PDAppearanceStream(doc)
            appearance.bBox = PDRectangle(400f, 40f)
            PDPageContentStream(doc, appearance).use { cs ->
                cs.setNonStrokingColor(1f, 0f, 0f)
                cs.addRect(0f, 0f, 400f, 40f)
                cs.fill()
            }
            val dict = PDAppearanceDictionary()
            dict.normalAppearance = PDAppearanceEntry(appearance.cosObject)
            square.appearance = dict
            page.annotations = listOf(square)
            doc.save(input)
        }
        // controprova delle coordinate: lo stesso rettangolo rosso come contenuto normale della pagina deve vedersi
        val content = File(workDir, "content-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            val page = PDPage(PDRectangle.A4)
            doc.addPage(page)
            PDPageContentStream(doc, page).use { cs ->
                cs.setNonStrokingColor(1f, 0f, 0f)
                cs.addRect(60f, 690f, 400f, 40f)
                cs.fill()
            }
            doc.save(content)
        }
        val contentPixel = renderCentre(content)
        assertTrue("coordinate di misura sbagliate (${Integer.toHexString(contentPixel)})", Color.red(contentPixel) > 200 && Color.green(contentPixel) < 80)
        val box = RectAnn(60f, 690f, 400f, 40f)
        // Nota: il PdfRenderer di questo Android non disegna le annotazioni, quindi la prova non può dimostrare da
        // sola che una fuga verrebbe vista; resta come protezione per versioni di Android che le disegnano.
        val out = PdfTools.applyEdits(workDir, input, mapOf(0 to listOf(box)))
        val after = renderCentre(out)
        assertTrue(
            "sotto il riquadro si vede ancora l'annotazione (colore ${Integer.toHexString(after)})",
            Color.red(after) > 240 && Color.green(after) > 240 && Color.blue(after) > 240,
        )
    }

    /** Colore al centro dell'area 60,690 400x40 (in punti PDF) della prima pagina, resa a scala 1. */
    private fun renderCentre(file: File): Int {
        android.os.ParcelFileDescriptor.open(file, android.os.ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
            android.graphics.pdf.PdfRenderer(pfd).use { renderer ->
                renderer.openPage(0).use { page ->
                    val bitmap = Bitmap.createBitmap(page.width, page.height, Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    try {
                        page.render(bitmap, null, null, android.graphics.pdf.PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                        return bitmap.getPixel(260, page.height - 710)
                    } finally {
                        bitmap.recycle()
                    }
                }
            }
        }
    }

    @Test
    fun redactionLeavesOtherPagesUntouched() {
        val input = makeTextPdf("PAGINA UNO SEGRETA", "PAGINA DUE VISIBILE")
        val out = PdfTools.applyEdits(workDir, input, mapOf(0 to listOf(RectAnn(60f, 690f, 400f, 40f))))
        PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            val stripper = PDFTextStripper()
            stripper.startPage = 2
            stripper.endPage = 2
            assertTrue(stripper.getText(doc).contains("PAGINA DUE"))
        }
    }

    // ---- OCR

    @Test
    fun ocrKeepsOriginalImageUntouched() {
        val input = makeImagePdf()
        val before = firstImageBytes(input)
        val outcome = PdfTools.ocr(context, input)
        assertEquals(1, outcome.ocrPages)
        assertEquals(0, outcome.skippedPages)
        assertTrue(text(outcome.file).contains("FABSCAN"))
        assertArrayEquals("l'immagine della pagina è stata ricodificata", before, firstImageBytes(outcome.file))
    }

    @Test
    fun ocrSkipsPagesThatAlreadyHaveText() {
        val e = assertThrows(IllegalStateException::class.java) {
            PdfTools.ocr(context, makeTextPdf("Questo documento ha gia del testo selezionabile"))
        }
        assertTrue(e.message.orEmpty().contains("già testo"))
    }

    // ---- password

    @Test
    fun protectThenUnlockRoundTrip() {
        val input = makeTextPdf("CONTENUTO RISERVATO")
        val protectedFile = PdfTools.protect(workDir, input, "prova-123")
        assertThrows(InvalidPasswordException::class.java) { PDDocument.load(protectedFile).close() }

        val wrong = assertThrows(PdfPasswordException::class.java) {
            PdfTools.unlockForImport(workDir, protectedFile, "sbagliata")
        }
        assertTrue(wrong.wrong)
        val missing = assertThrows(PdfPasswordException::class.java) {
            PdfTools.unlockForImport(workDir, protectedFile, null)
        }
        assertFalse(missing.wrong)

        val unlocked = PdfTools.unlockForImport(workDir, protectedFile, "prova-123")
        PDDocument.load(unlocked).use { doc ->
            assertFalse(doc.isEncrypted)
            assertEquals(1, doc.numberOfPages)
        }
        assertTrue(text(unlocked).contains("CONTENUTO RISERVATO"))
    }

    @Test
    fun unprotectedPdfIsImportedAsIs() {
        val input = makeTextPdf("normale")
        assertSame(input, PdfTools.unlockForImport(workDir, input, null))
    }

    // ---- comprimi a passi

    @Test
    fun lighterStepGivesSmallerFile() {
        val input = makeImagePdf()
        val big = PdfTools.compress(workDir, input, CompressionStep(200, 90))
        val small = PdfTools.compress(workDir, input, CompressionStep(50, 30))
        assertTrue("${small.length()} < ${big.length()}", small.length() < big.length())
    }
}
