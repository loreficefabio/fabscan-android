package it.lorefice.fabscan

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import it.lorefice.fabscan.android.PdfOpenException
import it.lorefice.fabscan.android.PdfOps
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID
import kotlin.math.max

@RunWith(AndroidJUnit4::class)
class PdfOpsTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
    }

    private fun makePdf(pages: Int): File {
        val file = File(context.cacheDir, "test-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            repeat(pages) { doc.addPage(PDPage()) }
            doc.save(file)
        }
        return file
    }

    @Test
    fun pageCountOfGeneratedPdfIsThree() {
        val file = makePdf(3)
        try {
            assertEquals(3, PdfOps.pageCount(file))
        } finally {
            file.delete()
        }
    }

    @Test
    fun renderPageReturnsBitmapWithLongSide400() {
        val file = makePdf(3)
        try {
            val bitmap = runBlocking { PdfOps.renderPage(file, 0, 400) }
            try {
                assertEquals(400, max(bitmap.width, bitmap.height))
                assertTrue(bitmap.width > 0 && bitmap.height > 0)
            } finally {
                bitmap.recycle()
            }
        } finally {
            file.delete()
        }
    }

    @Test
    fun textFileRenamedPdfThrowsPdfOpenException() {
        val file = File(context.cacheDir, "fake-${UUID.randomUUID()}.pdf")
        file.writeText("Questo non è un PDF.")
        try {
            assertThrows(PdfOpenException::class.java) { PdfOps.pageCount(file) }
        } finally {
            file.delete()
        }
    }
}
