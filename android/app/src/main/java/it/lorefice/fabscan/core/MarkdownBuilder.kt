package it.lorefice.fabscan.core

import kotlin.math.abs

data class TextLine(
    val text: String,
    val fontSize: Float,
    val isBold: Boolean,
    val pageIndex: Int,
    val y: Float,
)

object MarkdownBuilder {
    private const val SIZE_EPSILON = 0.01f
    private const val MAX_LINE_GAP = 1.5f
    private val NUMBERED = Regex("^(\\d+)[.)]\\s*(.*)$")

    fun build(lines: List<TextLine>): String {
        val usable = lines.filter { it.text.isNotBlank() }
        if (usable.isEmpty()) return ""
        val body = median(usable.map { it.fontSize })
        return usable.groupBy { it.pageIndex }
            .map { (_, pageLines) -> buildPage(pageLines.sortedBy { it.y }, body) }
            .filter { it.isNotEmpty() }
            .joinToString("\n\n---\n\n")
    }

    private fun buildPage(lines: List<TextLine>, body: Float): String {
        val blocks = mutableListOf<String>()
        var paragraph = StringBuilder()
        var inParagraph = false
        var lastSize = 0f
        var lastY = 0f
        val listBlock = mutableListOf<String>()

        fun flushParagraph() {
            if (inParagraph) {
                blocks.add(paragraph.toString())
                paragraph = StringBuilder()
                inParagraph = false
            }
        }

        fun flushList() {
            if (listBlock.isNotEmpty()) {
                blocks.add(listBlock.joinToString("\n"))
                listBlock.clear()
            }
        }

        for (line in lines) {
            val text = line.text.trim()
            val heading = headingPrefix(line.fontSize, body)
            val numbered = NUMBERED.matchEntire(text)
            when {
                heading != null -> {
                    flushParagraph()
                    flushList()
                    blocks.add(heading + escape(text))
                }
                numbered != null -> {
                    flushParagraph()
                    listBlock.add("${numbered.groupValues[1]}. " + escape(numbered.groupValues[2]))
                }
                text.first() in "•-*·" -> {
                    flushParagraph()
                    listBlock.add("- " + escape(text.drop(1).trimStart()))
                }
                else -> {
                    flushList()
                    val gap = line.y - lastY
                    if (inParagraph &&
                        abs(line.fontSize - lastSize) <= SIZE_EPSILON &&
                        gap > 0f && gap <= line.fontSize * MAX_LINE_GAP
                    ) {
                        val acc = paragraph.toString()
                        if (acc.length >= 2 && acc.last() == '-' && acc[acc.length - 2].isLetter()) {
                            paragraph.deleteCharAt(paragraph.length - 1)
                            paragraph.append(text)
                        } else {
                            paragraph.append(' ').append(text)
                        }
                    } else {
                        flushParagraph()
                        paragraph.append(escape(text))
                        inParagraph = true
                    }
                    lastSize = line.fontSize
                    lastY = line.y
                }
            }
        }
        flushParagraph()
        flushList()
        return blocks.joinToString("\n\n")
    }

    private fun headingPrefix(size: Float, body: Float): String? = when {
        body <= 0f -> null
        size >= body * 1.6f -> "# "
        size >= body * 1.3f -> "## "
        size >= body * 1.12f -> "### "
        else -> null
    }

    private fun escape(text: String): String = buildString {
        text.forEachIndexed { i, c ->
            if (c == '*' || c == '_' || (c == '#' && i == 0)) append('\\')
            append(c)
        }
    }

    private fun median(values: List<Float>): Float {
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2f
    }
}
