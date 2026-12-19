package com.example.ui.markdown

enum class TableAlignment {
    LEFT, CENTER, RIGHT
}

data class MarkdownListItem(
    val marker: String,
    val text: String,
    val indentLevel: Int = 0,
    val checked: Boolean? = null
)

data class MarkdownHeadingRef(
    val blockIndex: Int,
    val level: Int,
    val title: String
)

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class MathBlock(val latex: String) : MarkdownBlock
    data class BlockQuote(val lines: List<String>) : MarkdownBlock
    data class ListBlock(val items: List<MarkdownListItem>) : MarkdownBlock
    data class TableBlock(
        val headers: List<String>,
        val alignments: List<TableAlignment>,
        val rows: List<List<String>>
    ) : MarkdownBlock
    data object HorizontalRule : MarkdownBlock
}

object MarkdownParser {

    private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.+?)\\s*#*$")
    private val HR_REGEX = Regex("^(\\s*[-*_]\\s*){3,}$")
    private val TASK_LIST_REGEX = Regex("^(\\s*)[-*+]\\s+\\[([ xX])\\]\\s+(.*)$")
    private val UNORDERED_LIST_REGEX = Regex("^(\\s*)[-*+]\\s+(.*)$")
    private val ORDERED_LIST_REGEX = Regex("^(\\s*)(\\d+)\\.\\s+(.*)$")
    private val TABLE_DIVIDER_CELL_REGEX = Regex("^:?-{3,}:?$")

    fun parse(raw: String): List<MarkdownBlock> {
        val lines = raw.replace("\r\n", "\n").lines()
        val blocks = mutableListOf<MarkdownBlock>()
        val paragraphBuffer = mutableListOf<String>()

        fun flushParagraph() {
            if (paragraphBuffer.isNotEmpty()) {
                val joined = paragraphBuffer.joinToString("\n").trim()
                if (joined.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(joined))
                }
                paragraphBuffer.clear()
            }
        }

        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            // Blank line closes current paragraph
            if (trimmed.isEmpty()) {
                flushParagraph()
                i++
                continue
            }

            // Fenced code or math block (``` or ~~~)
            if (trimmed.startsWith("```") || trimmed.startsWith("~~~")) {
                flushParagraph()
                val fence = if (trimmed.startsWith("```")) "```" else "~~~"
                val lang = trimmed.removePrefix(fence).trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith(fence)) {
                    codeLines.add(lines[i])
                    i++
                }
                if (i < lines.size) i++ // consume closing fence
                val content = codeLines.joinToString("\n")
                if (lang.equals("math", ignoreCase = true) ||
                    lang.equals("latex", ignoreCase = true) ||
                    lang.equals("tex", ignoreCase = true) ||
                    lang.equals("katex", ignoreCase = true)
                ) {
                    if (content.isNotBlank()) {
                        blocks.add(MarkdownBlock.MathBlock(content.trim()))
                    }
                } else {
                    blocks.add(MarkdownBlock.CodeBlock(lang, content))
                }
                continue
            }

            // Display math block: $$ ... $$ (single-line or multi-line)
            if (trimmed.startsWith("$$")) {
                flushParagraph()
                val afterOpen = trimmed.removePrefix("$$")
                if (afterOpen.endsWith("$$") && afterOpen.length >= 2) {
                    val latex = afterOpen.removeSuffix("$$").trim()
                    if (latex.isNotEmpty()) {
                        blocks.add(MarkdownBlock.MathBlock(latex))
                    }
                    i++
                } else {
                    val mathLines = mutableListOf<String>()
                    if (afterOpen.isNotBlank()) mathLines.add(afterOpen)
                    i++
                    while (i < lines.size) {
                        val curTrim = lines[i].trim()
                        if (curTrim.endsWith("$$")) {
                            val beforeClose = curTrim.removeSuffix("$$").trim()
                            if (beforeClose.isNotEmpty()) mathLines.add(beforeClose)
                            i++
                            break
                        }
                        mathLines.add(lines[i])
                        i++
                    }
                    val latex = mathLines.joinToString("\n").trim()
                    if (latex.isNotEmpty()) {
                        blocks.add(MarkdownBlock.MathBlock(latex))
                    }
                }
                continue
            }

            // Display math block: \[ ... \] (single-line or multi-line)
            if (trimmed.startsWith("\\[")) {
                flushParagraph()
                val afterOpen = trimmed.removePrefix("\\[")
                if (afterOpen.endsWith("\\]")) {
                    val latex = afterOpen.removeSuffix("\\]").trim()
                    if (latex.isNotEmpty()) {
                        blocks.add(MarkdownBlock.MathBlock(latex))
                    }
                    i++
                } else {
                    val mathLines = mutableListOf<String>()
                    if (afterOpen.isNotBlank()) mathLines.add(afterOpen)
                    i++
                    while (i < lines.size) {
                        val curTrim = lines[i].trim()
                        if (curTrim.endsWith("\\]")) {
                            val beforeClose = curTrim.removeSuffix("\\]").trim()
                            if (beforeClose.isNotEmpty()) mathLines.add(beforeClose)
                            i++
                            break
                        }
                        mathLines.add(lines[i])
                        i++
                    }
                    val latex = mathLines.joinToString("\n").trim()
                    if (latex.isNotEmpty()) {
                        blocks.add(MarkdownBlock.MathBlock(latex))
                    }
                }
                continue
            }

            // Heading (# .. ######)
            val headingMatch = HEADING_REGEX.matchEntire(trimmed)
            if (headingMatch != null) {
                flushParagraph()
                val level = headingMatch.groupValues[1].length
                val title = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, title))
                i++
                continue
            }

            // Horizontal Rule
            if (HR_REGEX.matches(trimmed)) {
                flushParagraph()
                blocks.add(MarkdownBlock.HorizontalRule)
                i++
                continue
            }

            // GFM Table (header row + separator row)
            if (i + 1 < lines.size && isTableHeaderAndSeparator(lines[i], lines[i + 1])) {
                flushParagraph()
                val headers = splitTableRow(lines[i])
                val alignments = parseTableAlignments(lines[i + 1], headers.size)
                val rows = mutableListOf<List<String>>()
                i += 2
                while (i < lines.size && lines[i].contains("|") && lines[i].trim().isNotEmpty()) {
                    val cells = splitTableRow(lines[i])
                    if (cells.isEmpty()) break
                    val normalized = List(headers.size) { col -> cells.getOrElse(col) { "" } }
                    rows.add(normalized)
                    i++
                }
                blocks.add(MarkdownBlock.TableBlock(headers, alignments, rows))
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                flushParagraph()
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                    quoteLines.add(lines[i].trimStart().removePrefix(">").removePrefix(" "))
                    i++
                }
                blocks.add(MarkdownBlock.BlockQuote(quoteLines))
                continue
            }

            // List (task, unordered, or ordered)
            if (isListLine(line)) {
                flushParagraph()
                val listItems = mutableListOf<MarkdownListItem>()
                while (i < lines.size && isListLine(lines[i])) {
                    listItems.add(parseListItem(lines[i]))
                    i++
                }
                blocks.add(MarkdownBlock.ListBlock(listItems))
                continue
            }

            paragraphBuffer.add(line)
            i++
        }

        flushParagraph()
        return blocks
    }

    fun extractHeadings(blocks: List<MarkdownBlock>): List<MarkdownHeadingRef> {
        return blocks.mapIndexedNotNull { idx, block ->
            if (block is MarkdownBlock.Heading) {
                MarkdownHeadingRef(
                    blockIndex = idx,
                    level = block.level,
                    title = block.text
                )
            } else {
                null
            }
        }
    }

    private fun isListLine(line: String): Boolean {
        return TASK_LIST_REGEX.matches(line) ||
            UNORDERED_LIST_REGEX.matches(line) ||
            ORDERED_LIST_REGEX.matches(line)
    }

    private fun parseListItem(line: String): MarkdownListItem {
        TASK_LIST_REGEX.matchEntire(line)?.let { m ->
            val indent = m.groupValues[1].length / 2
            val isChecked = m.groupValues[2].equals("x", ignoreCase = true)
            return MarkdownListItem(
                marker = if (isChecked) "☑" else "☐",
                text = m.groupValues[3],
                indentLevel = indent.coerceAtMost(3),
                checked = isChecked
            )
        }
        ORDERED_LIST_REGEX.matchEntire(line)?.let { m ->
            val indent = m.groupValues[1].length / 2
            return MarkdownListItem(
                marker = "${m.groupValues[2]}.",
                text = m.groupValues[3],
                indentLevel = indent.coerceAtMost(3),
                checked = null
            )
        }
        UNORDERED_LIST_REGEX.matchEntire(line)?.let { m ->
            val indent = m.groupValues[1].length / 2
            val bullet = when (indent) {
                0 -> "•"
                1 -> "◦"
                else -> "▪"
            }
            return MarkdownListItem(
                marker = bullet,
                text = m.groupValues[2],
                indentLevel = indent.coerceAtMost(3),
                checked = null
            )
        }
        return MarkdownListItem(marker = "•", text = line.trim())
    }

    private fun isTableHeaderAndSeparator(headerLine: String, separatorLine: String): Boolean {
        if (!headerLine.contains("|") || !separatorLine.contains("|")) return false
        val headers = splitTableRow(headerLine)
        val sepCells = splitTableRow(separatorLine)
        if (headers.isEmpty() || sepCells.isEmpty()) return false
        return sepCells.all { TABLE_DIVIDER_CELL_REGEX.matches(it.trim()) }
    }

    private fun splitTableRow(line: String): List<String> {
        var trimmed = line.trim()
        if (trimmed.startsWith("|")) trimmed = trimmed.substring(1)
        if (trimmed.endsWith("|")) trimmed = trimmed.dropLast(1)
        return trimmed.split("|").map { it.trim() }
    }

    private fun parseTableAlignments(separatorLine: String, colCount: Int): List<TableAlignment> {
        val cells = splitTableRow(separatorLine)
        return List(colCount) { idx ->
            val cell = cells.getOrElse(idx) { "---" }.trim()
            when {
                cell.startsWith(":") && cell.endsWith(":") -> TableAlignment.CENTER
                cell.endsWith(":") -> TableAlignment.RIGHT
                else -> TableAlignment.LEFT
            }
        }
    }
}
