package it.lorefice.fabscan.core

import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayOutputStream

class PdfWriterTest {
    // Nei test Android non c'è javax.imageio: il writer non decodifica i JPEG, basta un flusso con SOI/EOI
    // (PDFBox legge dimensioni e numero di pagine dal dizionario, senza decodificare l'immagine).
    @Suppress("UNUSED_PARAMETER")
    private fun jpeg(w: Int, h: Int, grey: Boolean): ByteArray =
        byteArrayOf(0xFF.toByte(), 0xD8.toByte()) + ByteArray(64) { it.toByte() } + byteArrayOf(0xFF.toByte(), 0xD9.toByte())

    @Test
    fun singlePageHasGivenMediaBoxAndImageSize() {
        val page = PdfImagePage(jpeg(40, 60, grey = false), 40, 60, false, 595.28f, 841.7f)
        val out = ByteArrayOutputStream()
        PdfWriter.write(listOf(page), out, "Titolo")

        Loader.loadPDF(out.toByteArray()).use { doc ->
            assertEquals(1, doc.numberOfPages)
            val pdPage = doc.getPage(0)
            assertEquals(595.28f, pdPage.mediaBox.width, 0.01f)
            assertEquals(841.7f, pdPage.mediaBox.height, 0.01f)

            val images = pdPage.resources.xObjectNames
                .map { pdPage.resources.getXObject(it) }
                .filterIsInstance<PDImageXObject>()
            assertEquals(1, images.size)
            assertEquals(40, images[0].width)
            assertEquals(60, images[0].height)
        }
    }

    @Test
    fun thirtyFiveMixedPagesAreAllWritten() {
        val pages = (0 until 35).map { i ->
            val grey = i % 2 == 0
            PdfImagePage(jpeg(20, 30, grey), 20, 30, grey, 200f, 300f)
        }
        val out = ByteArrayOutputStream()
        PdfWriter.write(pages, out, "Multipagina")

        Loader.loadPDF(out.toByteArray()).use { doc ->
            assertEquals(35, doc.numberOfPages)
        }
    }

    @Test
    fun titleWithAccentAndParenthesesIsPreserved() {
        val page = PdfImagePage(jpeg(10, 10, grey = false), 10, 10, false, 100f, 100f)
        val out = ByteArrayOutputStream()
        PdfWriter.write(listOf(page), out, "Scansione è (1)")

        Loader.loadPDF(out.toByteArray()).use { doc ->
            assertEquals("Scansione è (1)", doc.documentInformation.title)
        }
    }

    // PDFBox ripara da solo un xref sbagliato: qui si controlla che ogni offset punti davvero a "N 0 obj".
    @Test
    fun xrefOffsetsPointToTheirObjects() {
        val pages = (0 until 12).map { PdfImagePage(jpeg(20, 30, it % 2 == 0), 20, 30, it % 2 == 0, 200f, 300f) }
        val out = ByteArrayOutputStream()
        PdfWriter.write(pages, out, "Scansione è (1)")
        val bytes = out.toByteArray()
        val text = String(bytes, Charsets.ISO_8859_1)
        val startxref = Regex("startxref\\n(\\d+)\\n%%EOF\\n$").find(text)!!.groupValues[1].toInt()
        assert(text.startsWith("xref\n", startxref))
        val entries = Regex("(\\d{10}) 00000 n \\n").findAll(text.substring(startxref)).map { it.groupValues[1].toInt() }.toList()
        assertEquals(3 + 3 * 12, entries.size)
        entries.forEachIndexed { i, off -> assert(text.startsWith("${i + 1} 0 obj\n", off)) { "oggetto ${i + 1} fuori posto" } }
    }

    @Test(expected = IllegalArgumentException::class)
    fun emptyPageListThrows() {
        PdfWriter.write(emptyList(), ByteArrayOutputStream(), "Vuoto")
    }
}
