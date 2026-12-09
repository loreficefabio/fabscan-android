package it.lorefice.fabscan.core

object PageRanges {
    fun parse(text: String, pageCount: Int): List<IntRange> {
        if (text.isBlank()) throw IllegalArgumentException("Nessuna pagina indicata")
        return text.split(",").map { raw ->
            val part = raw.trim()
            if (part.isEmpty()) throw IllegalArgumentException("Testo non valido: $text")
            val dash = part.indexOf('-')
            if (dash < 0) {
                val n = part.toIntOrNull() ?: throw IllegalArgumentException("Testo non valido: $part")
                if (n < 1) throw IllegalArgumentException("Testo non valido: $part")
                checkPage(n, pageCount)
                (n - 1)..(n - 1)
            } else {
                val start = part.substring(0, dash).trim().toIntOrNull()
                    ?: throw IllegalArgumentException("Testo non valido: $part")
                val endText = part.substring(dash + 1).trim()
                val end = if (endText.isEmpty()) pageCount else endText.toIntOrNull()
                    ?: throw IllegalArgumentException("Testo non valido: $part")
                if (start < 1 || end < 1) throw IllegalArgumentException("Testo non valido: $part")
                checkPage(start, pageCount)
                checkPage(end, pageCount)
                if (start > end) throw IllegalArgumentException("Intervallo non valido: $part")
                (start - 1)..(end - 1)
            }
        }
    }

    fun everyN(pageCount: Int, n: Int): List<IntRange> {
        require(n >= 1) { "Il numero di pagine per gruppo deve essere almeno 1" }
        require(pageCount >= 1) { "Il documento non ha pagine" }
        return (0 until pageCount step n).map { it..minOf(it + n - 1, pageCount - 1) }
    }

    private fun checkPage(n: Int, pageCount: Int) {
        if (n > pageCount) {
            throw IllegalArgumentException("Pagina $n oltre la fine (il documento ha $pageCount pagine)")
        }
    }
}
