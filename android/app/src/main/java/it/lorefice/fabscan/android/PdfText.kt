package it.lorefice.fabscan.android

import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import java.util.concurrent.ConcurrentHashMap

internal object PdfText {
    private val supported = ConcurrentHashMap<Char, Boolean>()

    // Helvetica (WinAnsi) non copre tutti i caratteri: quelli fuori diventano '?'
    // per non far fallire showText.
    fun sanitize(text: String): String = buildString {
        for (c in text) {
            val ok = supported.getOrPut(c) {
                runCatching { PDType1Font.HELVETICA.getStringWidth(c.toString()) }.isSuccess
            }
            append(if (ok) c else '?')
        }
    }

    fun widthAtSize1(text: String): Float =
        runCatching { PDType1Font.HELVETICA.getStringWidth(text) / 1000f }.getOrDefault(0f)
}
