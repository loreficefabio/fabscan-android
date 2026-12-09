package it.lorefice.fabscan

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.graphics.image.JPEGFactory
import com.tom_roush.pdfbox.pdmodel.graphics.image.PDImageXObject
import it.lorefice.fabscan.android.PageOp
import it.lorefice.fabscan.android.PdfTools
import it.lorefice.fabscan.core.CompressionLevel
import it.lorefice.fabscan.core.CropRect
import it.lorefice.fabscan.core.PageRanges
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Random
import java.util.UUID
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class PdfToolsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private lateinit var workDir: File

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
        workDir = File(context.cacheDir, "tools-test-${UUID.randomUUID()}").apply { mkdirs() }
    }

    @After
    fun tearDown() {
        workDir.deleteRecursively()
    }

    private fun makePdf(sizes: List<PDRectangle>, rotations: List<Int> = emptyList()): File {
        val file = File(workDir, "src-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            sizes.forEachIndexed { i, size ->
                val page = PDPage(size)
                if (i < rotations.size) page.rotation = rotations[i]
                doc.addPage(page)
            }
            doc.save(file)
        }
        return file
    }

    private fun makeBigImagePdf(): File {
        val file = File(workDir, "img-${UUID.randomUUID()}.pdf")
        val random = Random(42)
        val pixels = IntArray(2000 * 2000) { Color.rgb(random.nextInt(256), random.nextInt(256), random.nextInt(256)) }
        val bitmap = Bitmap.createBitmap(pixels, 2000, 2000, Bitmap.Config.ARGB_8888)
        try {
            PDDocument().use { doc ->
                val page = PDPage(PDRectangle.A4)
                doc.addPage(page)
                val image = JPEGFactory.createFromImage(doc, bitmap, 0.95f)
                PDPageContentStream(doc, page).use { cs ->
                    cs.drawImage(image, 0f, 0f, PDRectangle.A4.width, PDRectangle.A4.height)
                }
                doc.save(file)
            }
        } finally {
            bitmap.recycle()
        }
        return file
    }

    private fun pageWidths(file: File): List<Float> =
        PDDocument.load(file).use { doc -> (0 until doc.numberOfPages).map { doc.getPage(it).mediaBox.width } }

    private fun pageCount(file: File): Int =
        PDDocument.load(file).use { it.numberOfPages }

    @Test
    fun organizeReordersPages() {
        val sizes = listOf(PDRectangle.A4, PDRectangle.A5, PDRectangle.LETTER)
        val input = makePdf(sizes)
        val out = PdfTools.organize(workDir, input, listOf(PageOp(2, 0), PageOp(0, 0), PageOp(1, 0)))
        val widths = pageWidths(out)
        assertEquals(3, widths.size)
        assertEquals(PDRectangle.LETTER.width, widths[0], 0.5f)
        assertEquals(PDRectangle.A4.width, widths[1], 0.5f)
        assertEquals(PDRectangle.A5.width, widths[2], 0.5f)
    }

    @Test
    fun organizeDuplicatesPages() {
        val input = makePdf(listOf(PDRectangle.A4, PDRectangle.A5))
        val out = PdfTools.organize(workDir, input, listOf(PageOp(0, 0), PageOp(0, 0), PageOp(1, 0)))
        val widths = pageWidths(out)
        assertEquals(3, widths.size)
        assertEquals(widths[0], widths[1], 0.5f)
        assertEquals(PDRectangle.A5.width, widths[2], 0.5f)
    }

    @Test
    fun organizeDeletesPages() {
        val input = makePdf(listOf(PDRectangle.A4, PDRectangle.A5, PDRectangle.LETTER))
        val out = PdfTools.organize(workDir, input, listOf(PageOp(0, 0), PageOp(2, 0)))
        val widths = pageWidths(out)
        assertEquals(2, widths.size)
        assertEquals(PDRectangle.A4.width, widths[0], 0.5f)
        assertEquals(PDRectangle.LETTER.width, widths[1], 0.5f)
    }

    @Test
    fun organizeAddsRotationToExistingOne() {
        val input = makePdf(listOf(PDRectangle.A4, PDRectangle.A4), rotations = listOf(0, 90))
        val out = PdfTools.organize(workDir, input, listOf(PageOp(0, 90), PageOp(1, 90)))
        PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(180, doc.getPage(1).rotation)
        }
    }

    @Test
    fun organizeDuplicateRotationsAreIndependent() {
        val input = makePdf(listOf(PDRectangle.A4))
        val out = PdfTools.organize(workDir, input, listOf(PageOp(0, 90), PageOp(0, 0)))
        PDDocument.load(out).use { doc ->
            assertEquals(2, doc.numberOfPages)
            assertEquals(90, doc.getPage(0).rotation)
            assertEquals(0, doc.getPage(1).rotation)
        }
    }

    @Test
    fun splitByRanges() {
        val input = makePdf(listOf(PDRectangle.A4, PDRectangle.A5, PDRectangle.LETTER))
        val parts = PdfTools.split(workDir, input, PageRanges.parse("1-2, 3", 3))
        assertEquals(2, parts.size)
        assertEquals(2, pageCount(parts[0]))
        assertEquals(1, pageCount(parts[1]))
    }

    @Test
    fun splitEveryNPages() {
        val input = makePdf(List(5) { PDRectangle.A4 })
        val parts = PdfTools.split(workDir, input, PageRanges.everyN(5, 2))
        assertEquals(3, parts.size)
        assertEquals(listOf(2, 2, 1), parts.map { pageCount(it) })
    }

    @Test
    fun mergeKeepsPageOrder() {
        val first = makePdf(listOf(PDRectangle.A4, PDRectangle.A5))
        val second = makePdf(listOf(PDRectangle.LETTER, PDRectangle.A4, PDRectangle.A5))
        val out = PdfTools.merge(workDir, listOf(first, second))
        val widths = pageWidths(out)
        assertEquals(5, widths.size)
        assertEquals(PDRectangle.A4.width, widths[0], 0.5f)
        assertEquals(PDRectangle.A5.width, widths[1], 0.5f)
        assertEquals(PDRectangle.LETTER.width, widths[2], 0.5f)
        assertEquals(PDRectangle.A4.width, widths[3], 0.5f)
        assertEquals(PDRectangle.A5.width, widths[4], 0.5f)
    }

    @Test
    fun compressMediaShrinksBigImagePdf() {
        val input = makeBigImagePdf()
        val out = PdfTools.compress(workDir, input, CompressionLevel.MEDIA)
        assertTrue("atteso file più piccolo: ${input.length()} -> ${out.length()}", out.length() < input.length())
        PDDocument.load(out).use { doc ->
            assertEquals(1, doc.numberOfPages)
            val resources = doc.getPage(0).resources
            val name = resources.xObjectNames.first()
            val image = resources.getXObject(name) as PDImageXObject
            assertTrue("larghezza attesa < 2000, trovata ${image.width}", image.width < 2000)
        }
    }

    @Test
    fun cropSetsCropBoxAndMediaBox() {
        val input = makePdf(listOf(PDRectangle.A4, PDRectangle.A5))
        val out = PdfTools.crop(workDir, input, mapOf(0 to CropRect(0.1f, 0.2f, 0.6f, 0.7f)))
        PDDocument.load(out).use { doc ->
            val expectedX = PDRectangle.A4.width * 0.1f
            val expectedY = PDRectangle.A4.height * (1f - 0.7f)
            val expectedW = PDRectangle.A4.width * 0.5f
            val expectedH = PDRectangle.A4.height * 0.5f
            val cropBox = doc.getPage(0).cropBox
            assertEquals(expectedX, cropBox.lowerLeftX, 0.5f)
            assertEquals(expectedY, cropBox.lowerLeftY, 0.5f)
            assertEquals(expectedW, cropBox.width, 0.5f)
            assertEquals(expectedH, cropBox.height, 0.5f)
            val mediaBox = doc.getPage(0).mediaBox
            assertEquals(expectedX, mediaBox.lowerLeftX, 0.5f)
            assertEquals(expectedY, mediaBox.lowerLeftY, 0.5f)
            // La pagina non ritagliata resta intatta.
            assertEquals(PDRectangle.A5.width, doc.getPage(1).mediaBox.width, 0.5f)
        }
    }

    @Test
    fun toJpegsRendersA4At150Dpi() {
        val input = makePdf(listOf(PDRectangle.A4))
        val outDir = File(workDir, "jpg").apply { mkdirs() }
        val files = PdfTools.toJpegs(input, "Prova", 150, outDir)
        assertEquals(1, files.size)
        assertTrue(files[0].name.endsWith(".jpg"))
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(files[0].absolutePath, bounds)
        assertTrue("larghezza attesa 1240 ±2, trovata ${bounds.outWidth}", abs(bounds.outWidth - 1240) <= 2)
    }
}
