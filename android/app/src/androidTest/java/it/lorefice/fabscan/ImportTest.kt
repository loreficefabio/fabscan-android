package it.lorefice.fabscan

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import it.lorefice.fabscan.android.PdfOps
import it.lorefice.fabscan.core.ArchiveStore
import it.lorefice.fabscan.core.DocKind
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.UUID

@RunWith(AndroidJUnit4::class)
class ImportTest {
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun setUp() {
        PDFBoxResourceLoader.init(context)
    }

    @Test
    fun createPdfStoresPdfDocumentWithPageCountAndSourceFile() {
        val src = File(context.cacheDir, "import-${UUID.randomUUID()}.pdf")
        PDDocument().use { doc ->
            repeat(3) { doc.addPage(PDPage()) }
            doc.save(src)
        }
        val root = File(context.filesDir, "archive-test-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val store = ArchiveStore(root)
            val count = PdfOps.pageCount(src)
            val doc = store.createPdf(src, "Bolletta", count)

            assertEquals(DocKind.PDF, doc.kind)
            assertEquals(3, doc.pageCount)
            val stored = store.pdfFile(doc)
            assertTrue(stored.exists())
            assertArrayEquals(src.readBytes(), stored.readBytes())
            assertEquals(doc, store.get(doc.id))
        } finally {
            root.deleteRecursively()
            src.delete()
        }
    }
}
