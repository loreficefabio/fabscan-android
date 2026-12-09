package it.lorefice.fabscan.android

import org.junit.Assert.assertEquals
import org.junit.Test

class ExporterTest {
    @Test
    fun stripsForbiddenCharactersAndAppendsExtension() {
        assertEquals("Bolletta 112026.pdf", Exporter.pdfFileName("Bolletta 11/2026?"))
    }

    @Test
    fun blankNameFallsBackToScansione() {
        assertEquals("Scansione.pdf", Exporter.pdfFileName("  "))
    }

    @Test
    fun doesNotDoublePdfExtensionCaseInsensitively() {
        assertEquals("a.pdf", Exporter.pdfFileName("a.pdf"))
        assertEquals("a.PDF", Exporter.pdfFileName("a.PDF"))
    }
}
