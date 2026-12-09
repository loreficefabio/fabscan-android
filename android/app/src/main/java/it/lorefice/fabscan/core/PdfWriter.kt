package it.lorefice.fabscan.core

import java.io.BufferedOutputStream
import java.io.OutputStream
import java.util.Locale

/**
 * Una pagina fatta da una sola immagine. Di norma [jpeg] contiene un JPEG già compresso; con [mono] contiene
 * invece pixel a 1 bit (righe allineate al byte, 1 = bianco) compressi con Deflate: per il bianco e nero
 * pesa una frazione di un JPEG e il testo resta nitido.
 */
class PdfImagePage(
    val jpeg: ByteArray,
    val pixelW: Int,
    val pixelH: Int,
    val grey: Boolean,
    val widthPt: Float,
    val heightPt: Float,
    val mono: Boolean = false
)

object PdfWriter {
    fun write(pages: List<PdfImagePage>, out: OutputStream, title: String) {
        require(pages.isNotEmpty()) { "Nessuna pagina da scrivere" }

        val buf = CountingOutputStream(BufferedOutputStream(out))
        fun emit(s: String) = buf.write(s.toByteArray(Charsets.ISO_8859_1))

        val n = pages.size
        val infoObj = 3 + 3 * n
        val size = infoObj + 1
        val offsets = LongArray(infoObj + 1)

        fun startObject(num: Int) {
            offsets[num] = buf.count
            emit("$num 0 obj\n")
        }

        fun endObject() = emit("endobj\n")

        emit("%PDF-1.4\n%âãÏÓ\n")

        startObject(1)
        emit("<< /Type /Catalog /Pages 2 0 R >>\n")
        endObject()

        val kids = (0 until n).joinToString(" ") { "${3 + 3 * it} 0 R" }
        startObject(2)
        emit("<< /Type /Pages /Kids [$kids] /Count $n >>\n")
        endObject()

        pages.forEachIndexed { i, page ->
            val pageObj = 3 + 3 * i
            val imageObj = 4 + 3 * i
            val contentObj = 5 + 3 * i
            val w = fmt(page.widthPt)
            val h = fmt(page.heightPt)
            val colorSpace = if (page.grey || page.mono) "/DeviceGray" else "/DeviceRGB"
            val bits = if (page.mono) 1 else 8
            val filter = if (page.mono) "/FlateDecode" else "/DCTDecode"
            val content = "q $w 0 0 $h 0 0 cm /Im0 Do Q"

            startObject(pageObj)
            emit(
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 $w $h] " +
                    "/Resources << /XObject << /Im0 $imageObj 0 R >> >> /Contents $contentObj 0 R >>\n"
            )
            endObject()

            startObject(imageObj)
            emit(
                "<< /Type /XObject /Subtype /Image /Width ${page.pixelW} /Height ${page.pixelH} " +
                    "/ColorSpace $colorSpace /BitsPerComponent $bits /Filter $filter " +
                    "/Length ${page.jpeg.size} >>\nstream\n"
            )
            buf.write(page.jpeg)
            emit("\nendstream\n")
            endObject()

            startObject(contentObj)
            emit("<< /Length ${content.length} >>\nstream\n$content\nendstream\n")
            endObject()
        }

        startObject(infoObj)
        emit("<< /Title ${pdfString(title)} /Producer (FabScan) >>\n")
        endObject()

        val xrefPos = buf.count
        emit("xref\n0 $size\n")
        emit("0000000000 65535 f \n")
        for (num in 1..infoObj) {
            emit(String.format(Locale.ROOT, "%010d 00000 n \n", offsets[num]))
        }
        emit("trailer\n<< /Size $size /Root 1 0 R /Info $infoObj 0 R >>\nstartxref\n$xrefPos\n%%EOF\n")
        buf.flush()
    }

    /** Comprime con Deflate i pixel a 1 bit di [ImageOps.bwPacked]. */
    fun deflate(raw: ByteArray): ByteArray {
        val deflater = java.util.zip.Deflater(9)
        try {
            deflater.setInput(raw)
            deflater.finish()
            val out = java.io.ByteArrayOutputStream(raw.size / 8 + 64)
            val chunk = ByteArray(16 * 1024)
            while (!deflater.finished()) {
                val n = deflater.deflate(chunk)
                out.write(chunk, 0, n)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun fmt(v: Float): String = String.format(Locale.ROOT, "%.2f", v)

    private fun pdfString(s: String): String {
        if (s.all { it.code in 0x20..0x7E }) {
            val escaped = s.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)")
            return "($escaped)"
        }
        val hex = StringBuilder("<FEFF")
        for (b in s.toByteArray(Charsets.UTF_16BE)) {
            hex.append(String.format(Locale.ROOT, "%02X", b.toInt() and 0xFF))
        }
        return hex.append('>').toString()
    }

    private class CountingOutputStream(private val delegate: OutputStream) : OutputStream() {
        var count: Long = 0
            private set

        override fun write(b: Int) {
            delegate.write(b)
            count++
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            delegate.write(b, off, len)
            count += len.toLong()
        }

        override fun flush() {
            delegate.flush()
        }
    }
}
