package it.lorefice.fabscan.core

import org.apache.pdfbox.Loader
import org.apache.pdfbox.cos.COSStream
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater

class PdfWriterMonoTest {
    @Test
    fun monoPageIsOneBitFlateGrey() {
        val w = 64
        val h = 40
        val raw = ByteArray(((w + 7) / 8) * h) { if (it % 3 == 0) 0x00 else 0xFF.toByte() }
        val packed = PdfWriter.deflate(raw)
        val out = ByteArrayOutputStream()
        PdfWriter.write(listOf(PdfImagePage(packed, w, h, false, 595.28f, 371.8f, mono = true)), out, "Mono")

        Loader.loadPDF(out.toByteArray()).use { doc ->
            val page = doc.getPage(0)
            val image = page.resources.xObjectNames.map { page.resources.getXObject(it) }
                .filterIsInstance<PDImageXObject>().single()
            assertEquals(w, image.width)
            assertEquals(h, image.height)
            assertEquals(1, image.bitsPerComponent)
            assertEquals("DeviceGray", image.colorSpace.name)
            val stream = image.cosObject as COSStream
            assertArrayEquals(packed, stream.createRawInputStream().use { it.readBytes() })
        }
    }

    @Test
    fun deflateRoundTripsAndShrinksBlankPages() {
        val raw = ByteArray(200 * 300) { 0xFF.toByte() }
        val packed = PdfWriter.deflate(raw)
        assertTrue("compresso: ${packed.size}", packed.size < raw.size / 50)
        val inflater = Inflater()
        inflater.setInput(packed)
        val back = ByteArray(raw.size)
        assertEquals(raw.size, inflater.inflate(back))
        assertArrayEquals(raw, back)
    }
}
