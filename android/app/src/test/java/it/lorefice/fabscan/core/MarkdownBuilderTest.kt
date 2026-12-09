package it.lorefice.fabscan.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownBuilderTest {
    private fun line(
        text: String,
        fontSize: Float = 10f,
        y: Float,
        pageIndex: Int = 0,
        isBold: Boolean = false,
    ) = TextLine(text, fontSize, isBold, pageIndex, y)

    @Test
    fun emptyInputProducesEmptyMarkdown() {
        assertEquals("", MarkdownBuilder.build(emptyList()))
    }

    @Test
    fun largeTitleBecomesH1() {
        val lines = listOf(
            line("Titolo", fontSize = 17f, y = 50f),
            line("Riga uno", y = 100f),
            line("Riga due", y = 112f),
            line("Riga tre", y = 124f),
            line("Riga quattro", y = 136f),
        )
        assertEquals("# Titolo\n\nRiga uno Riga due Riga tre Riga quattro", MarkdownBuilder.build(lines))
    }

    @Test
    fun mediumTitleBecomesH2() {
        val lines = listOf(
            line("Sottotitolo", fontSize = 13.5f, y = 50f),
            line("Corpo uno", y = 100f),
            line("Corpo due", y = 112f),
            line("Corpo tre", y = 124f),
        )
        assertTrue(MarkdownBuilder.build(lines).startsWith("## Sottotitolo"))
    }

    @Test
    fun smallTitleBecomesH3() {
        val lines = listOf(
            line("Titolo minore", fontSize = 11.5f, y = 50f),
            line("Corpo uno", y = 100f),
            line("Corpo due", y = 112f),
            line("Corpo tre", y = 124f),
        )
        assertTrue(MarkdownBuilder.build(lines).startsWith("### Titolo minore"))
    }

    @Test
    fun consecutiveCloseLinesJoinIntoOneParagraph() {
        val lines = listOf(
            line("Prima riga", y = 100f),
            line("seconda riga", y = 112f),
        )
        assertEquals("Prima riga seconda riga", MarkdownBuilder.build(lines))
    }

    @Test
    fun distantLinesBecomeSeparateParagraphs() {
        val lines = listOf(
            line("Primo paragrafo", y = 100f),
            line("Secondo paragrafo", y = 140f),
        )
        assertEquals("Primo paragrafo\n\nSecondo paragrafo", MarkdownBuilder.build(lines))
    }

    @Test
    fun differentFontSizeBreaksParagraph() {
        val lines = listOf(
            line("Corpo", y = 100f),
            line("Nota", fontSize = 12f, y = 112f),
        )
        assertEquals("Corpo\n\nNota", MarkdownBuilder.build(lines))
    }

    @Test
    fun hyphenatedWordIsRejoined() {
        val lines = listOf(
            line("parola-", y = 100f),
            line("spezzata", y = 112f),
        )
        assertEquals("parolaspezzata", MarkdownBuilder.build(lines))
    }

    @Test
    fun bulletMarkersBecomeDashList() {
        val lines = listOf(
            line("• Primo", y = 100f),
            line("- Secondo", y = 112f),
            line("* Terzo", y = 124f),
            line("· Quarto", y = 136f),
        )
        assertEquals("- Primo\n- Secondo\n- Terzo\n- Quarto", MarkdownBuilder.build(lines))
    }

    @Test
    fun numberedMarkersBecomeDotList() {
        val lines = listOf(
            line("1. Uno", y = 100f),
            line("2) Due", y = 112f),
            line("10. Dieci", y = 124f),
        )
        assertEquals("1. Uno\n2. Due\n10. Dieci", MarkdownBuilder.build(lines))
    }

    @Test
    fun specialCharactersAreEscaped() {
        val lines = listOf(line("testo *importante* e _sottolineato_", y = 100f))
        assertEquals("testo \\*importante\\* e \\_sottolineato\\_", MarkdownBuilder.build(lines))
    }

    @Test
    fun hashAtLineStartIsEscapedInBodyText() {
        val lines = listOf(line("# non è un titolo", y = 100f))
        assertEquals("\\# non è un titolo", MarkdownBuilder.build(lines))
    }

    @Test
    fun pagesAreSeparatedByHorizontalRule() {
        val lines = listOf(
            line("Prima pagina", y = 100f, pageIndex = 0),
            line("Seconda pagina", y = 100f, pageIndex = 1),
        )
        assertEquals("Prima pagina\n\n---\n\nSeconda pagina", MarkdownBuilder.build(lines))
    }

    @Test
    fun blankLinesAreIgnored() {
        val lines = listOf(
            line("   ", y = 90f),
            line("Testo", y = 100f),
        )
        assertEquals("Testo", MarkdownBuilder.build(lines))
    }

    @Test
    fun realisticDocument() {
        val lines = listOf(
            line("Contratto di locazione", fontSize = 20f, y = 60f, isBold = true),
            line("Il presente contratto", y = 120f),
            line("è stipulato tra le parti.", y = 132f),
            line("• Durata: 4 anni", y = 170f),
            line("• Canone: 500 euro", y = 182f),
        )
        val md = MarkdownBuilder.build(lines)
        assertTrue(md.startsWith("# Contratto di locazione"))
        assertTrue(md.contains("Il presente contratto è stipulato tra le parti."))
        assertTrue(md.contains("- Durata: 4 anni\n- Canone: 500 euro"))
    }
}
