package site.sangyong.zhixu.ui.agent

object AgentPageRangeParser {
    fun parse(raw: String, maxPage: Int): Result<List<Int>> {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return Result.success(emptyList())
        if (maxPage < 1) return Result.failure(IllegalArgumentException("论文页数无效。"))

        val result = linkedSetOf<Int>()
        val parts = trimmed.split(Regex("[,，、;；]+"))
        for (part in parts) {
            val token = part.trim()
            if (token.isEmpty()) continue
            val rangeParts = token.split(Regex("[-–—~至到]"))
            when (rangeParts.size) {
                1 -> {
                    val p = rangeParts[0].trim().toIntOrNull()
                        ?: return Result.failure(IllegalArgumentException("页码「$token」格式无效，请输入如 1-3, 5"))
                    if (p !in 1..maxPage) {
                        return Result.failure(IllegalArgumentException("页码 $p 超出范围（共 $maxPage 页）"))
                    }
                    result.add(p)
                }
                2 -> {
                    val start = rangeParts[0].trim().toIntOrNull()
                        ?: return Result.failure(IllegalArgumentException("范围「$token」格式无效"))
                    val end = rangeParts[1].trim().toIntOrNull()
                        ?: return Result.failure(IllegalArgumentException("范围「$token」格式无效"))
                    if (start !in 1..maxPage || end !in 1..maxPage || start > end) {
                        return Result.failure(IllegalArgumentException("页码范围「$token」无效（共 $maxPage 页）"))
                    }
                    for (p in start..end) {
                        result.add(p)
                    }
                }
                else -> return Result.failure(IllegalArgumentException("页码范围「$token」格式无效"))
            }
        }
        return Result.success(result.sorted())
    }

    fun format(pages: List<Int>): String {
        if (pages.isEmpty()) return ""
        val sorted = pages.distinct().sorted()
        val out = mutableListOf<String>()
        var start = sorted[0]
        var prev = sorted[0]
        for (i in 1 until sorted.size) {
            val cur = sorted[i]
            if (cur == prev + 1) {
                prev = cur
            } else {
                out.add(if (start == prev) "$start" else "$start-$prev")
                start = cur
                prev = cur
            }
        }
        out.add(if (start == prev) "$start" else "$start-$prev")
        return out.joinToString(", ")
    }
}

sealed interface MarkdownInline {
    data class Text(val value: String) : MarkdownInline
    data class Bold(val children: List<MarkdownInline>) : MarkdownInline
    data class Italic(val children: List<MarkdownInline>) : MarkdownInline
    data class Strike(val children: List<MarkdownInline>) : MarkdownInline
    data class Code(val value: String) : MarkdownInline
    data class Link(val label: String, val url: String) : MarkdownInline
    data class Math(val latex: String) : MarkdownInline
}

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val inlines: List<MarkdownInline>) : MarkdownBlock
    data class Paragraph(val inlines: List<MarkdownInline>) : MarkdownBlock
    data class BulletList(val items: List<List<MarkdownInline>>) : MarkdownBlock
    data class OrderedList(val items: List<Pair<Int, List<MarkdownInline>>>) : MarkdownBlock
    data class Blockquote(val lines: List<List<MarkdownInline>>) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class MathBlock(val latex: String) : MarkdownBlock
    data class TableBlock(
        val headers: List<List<MarkdownInline>>,
        val rows: List<List<List<MarkdownInline>>>
    ) : MarkdownBlock
    data object Divider : MarkdownBlock
}

object AgentMarkdownParser {
    private val headingRegex = Regex("^(#{1,4})\\s+(.+)$")
    private val bulletRegex = Regex("^\\s*[-*+]\\s+(.+)$")
    private val orderedRegex = Regex("^\\s*(\\d+)[.)]\\s+(.+)$")
    private val dividerRegex = Regex("^\\s*(?:---|\\*\\*\\*|___)\\s*$")

    private const val MAX_CACHE_ENTRIES = 64
    private const val STREAM_SPLIT_MIN_LEN = 320
    private val fullParseCache = LinkedHashMap<String, List<MarkdownBlock>>()
    private var lastPrefixText: String = ""
    private var lastPrefixBlocks: List<MarkdownBlock> = emptyList()

    private fun cacheGet(key: String): List<MarkdownBlock>? {
        val hit = fullParseCache[key] ?: return null
        fullParseCache.remove(key)
        fullParseCache[key] = hit
        return hit
    }

    private fun cachePut(key: String, value: List<MarkdownBlock>) {
        if (fullParseCache.size >= MAX_CACHE_ENTRIES) {
            val oldest = fullParseCache.keys.firstOrNull()
            if (oldest != null) fullParseCache.remove(oldest)
        }
        fullParseCache[key] = value
    }

    /**
     * Finds the character index right after the last top-level blank line (`\n\n`)
     * outside fenced code blocks and display math blocks, allowing incremental
     * parsing of long streaming AI replies without re-parsing completed paragraphs.
     */
    private fun findSafeBlockSplitIndex(text: String): Int {
        var idx = 0
        var inFence = false
        var inDollarMath = false
        var inBracketMath = false
        var lastSafeSplit = -1
        val len = text.length

        while (idx < len) {
            var lineEnd = text.indexOf('\n', idx)
            if (lineEnd < 0) lineEnd = len
            val trimmed = text.substring(idx, lineEnd).trim()

            when {
                trimmed.startsWith("```") && !inDollarMath && !inBracketMath -> {
                    inFence = !inFence
                }
                !inFence && !inBracketMath && trimmed.startsWith("$$") -> {
                    val after = trimmed.removePrefix("$$")
                    if (!after.contains("$$")) {
                        inDollarMath = !inDollarMath
                    }
                }
                !inFence && inDollarMath && trimmed.contains("$$") -> {
                    inDollarMath = false
                }
                !inFence && !inDollarMath && trimmed.startsWith("\\[") -> {
                    if (!trimmed.contains("\\]")) inBracketMath = true
                }
                !inFence && inBracketMath && trimmed.contains("\\]") -> {
                    inBracketMath = false
                }
                !inFence && !inDollarMath && !inBracketMath && trimmed.isEmpty() -> {
                    if (lineEnd < len) {
                        lastSafeSplit = lineEnd + 1
                    }
                }
            }

            if (lineEnd >= len) break
            idx = lineEnd + 1
        }
        return lastSafeSplit
    }

    fun parse(raw: String): List<MarkdownBlock> {
        val text = raw.replace("\r\n", "\n")
        if (text.isBlank()) return emptyList()
        cacheGet(text)?.let { return it }

        val result = if (text.length > STREAM_SPLIT_MIN_LEN) {
            val splitIdx = findSafeBlockSplitIndex(text)
            if (splitIdx in 1 until text.length) {
                val prefix = text.substring(0, splitIdx)
                val tail = text.substring(splitIdx)
                val prefixBlocks = if (prefix == lastPrefixText) {
                    lastPrefixBlocks
                } else {
                    parseUncached(prefix).also {
                        lastPrefixText = prefix
                        lastPrefixBlocks = it
                    }
                }
                val tailBlocks = parseUncached(tail)
                if (tailBlocks.isEmpty()) prefixBlocks else prefixBlocks + tailBlocks
            } else {
                parseUncached(text)
            }
        } else {
            parseUncached(text)
        }
        cachePut(text, result)
        return result
    }

    private fun parseUncached(text: String): List<MarkdownBlock> {
        if (text.isBlank()) return emptyList()
        val lines = text.split('\n')
        val blocks = mutableListOf<MarkdownBlock>()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            // Fenced code block ```
            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val buf = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    buf.add(lines[i])
                    i++
                }
                if (i < lines.size && lines[i].trim().startsWith("```")) i++
                blocks.add(MarkdownBlock.CodeBlock(lang, buf.joinToString("\n")))
                continue
            }

            // Display math block $$...$$ or \[...\]
            if (trimmed.startsWith("$$")) {
                val afterOpen = trimmed.removePrefix("$$")
                if (afterOpen.contains("$$")) {
                    val latex = afterOpen.substringBefore("$$").trim()
                    if (latex.isNotEmpty()) blocks.add(MarkdownBlock.MathBlock(latex))
                    i++
                    continue
                }
                val buf = mutableListOf<String>()
                if (afterOpen.isNotBlank()) buf.add(afterOpen)
                i++
                var closed = false
                while (i < lines.size) {
                    val cur = lines[i]
                    val curTrim = cur.trim()
                    if (curTrim.contains("$$")) {
                        val beforeClose = cur.substringBefore("$$")
                        if (beforeClose.isNotBlank()) buf.add(beforeClose)
                        closed = true
                        i++
                        break
                    }
                    buf.add(cur)
                    i++
                }
                val latex = buf.joinToString("\n").trim()
                if (closed && latex.isNotEmpty()) {
                    blocks.add(MarkdownBlock.MathBlock(latex))
                } else if (latex.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(listOf(MarkdownInline.Text("$$$latex"))))
                }
                continue
            }

            if (trimmed.startsWith("\\[")) {
                val afterOpen = trimmed.removePrefix("\\[")
                if (afterOpen.contains("\\]")) {
                    val latex = afterOpen.substringBefore("\\]").trim()
                    if (latex.isNotEmpty()) blocks.add(MarkdownBlock.MathBlock(latex))
                    i++
                    continue
                }
                val buf = mutableListOf<String>()
                if (afterOpen.isNotBlank()) buf.add(afterOpen)
                i++
                var closed = false
                while (i < lines.size) {
                    val cur = lines[i]
                    if (cur.contains("\\]")) {
                        val before = cur.substringBefore("\\]")
                        if (before.isNotBlank()) buf.add(before)
                        closed = true
                        i++
                        break
                    }
                    buf.add(cur)
                    i++
                }
                val latex = buf.joinToString("\n").trim()
                if (closed && latex.isNotEmpty()) {
                    blocks.add(MarkdownBlock.MathBlock(latex))
                } else if (latex.isNotEmpty()) {
                    blocks.add(MarkdownBlock.Paragraph(listOf(MarkdownInline.Text("\\[$latex"))))
                }
                continue
            }

            // Divider
            if (dividerRegex.matches(trimmed)) {
                blocks.add(MarkdownBlock.Divider)
                i++
                continue
            }

            // Heading
            val headingMatch = headingRegex.matchEntire(trimmed)
            if (headingMatch != null) {
                val level = headingMatch.groupValues[1].length
                val content = headingMatch.groupValues[2].trim()
                blocks.add(MarkdownBlock.Heading(level, parseInlines(content)))
                i++
                continue
            }

            // GFM Table
            if (trimmed.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
                val headers = splitTableCells(trimmed).map { parseInlines(it) }
                i += 2
                val rows = mutableListOf<List<List<MarkdownInline>>>()
                while (i < lines.size && lines[i].trim().contains('|') && lines[i].trim().isNotEmpty()) {
                    val cells = splitTableCells(lines[i].trim()).map { parseInlines(it) }
                    rows.add(cells)
                    i++
                }
                blocks.add(MarkdownBlock.TableBlock(headers, rows))
                continue
            }

            // Blockquote
            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<List<MarkdownInline>>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    val body = lines[i].trim().removePrefix(">").trimStart()
                    if (body.isNotEmpty()) quoteLines.add(parseInlines(body))
                    i++
                }
                if (quoteLines.isNotEmpty()) blocks.add(MarkdownBlock.Blockquote(quoteLines))
                continue
            }

            // Bullet list
            if (bulletRegex.matches(line)) {
                val items = mutableListOf<List<MarkdownInline>>()
                while (i < lines.size) {
                    val m = bulletRegex.matchEntire(lines[i]) ?: break
                    items.add(parseInlines(m.groupValues[1].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.BulletList(items))
                continue
            }

            // Ordered list
            if (orderedRegex.matches(line)) {
                val items = mutableListOf<Pair<Int, List<MarkdownInline>>>()
                while (i < lines.size) {
                    val m = orderedRegex.matchEntire(lines[i]) ?: break
                    val num = m.groupValues[1].toIntOrNull() ?: (items.size + 1)
                    items.add(num to parseInlines(m.groupValues[2].trim()))
                    i++
                }
                blocks.add(MarkdownBlock.OrderedList(items))
                continue
            }

            // Paragraph
            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val t = lines[i].trim()
                if (t.isEmpty() ||
                    t.startsWith("```") ||
                    t.startsWith("$$") ||
                    t.startsWith("\\[") ||
                    dividerRegex.matches(t) ||
                    headingRegex.matches(t) ||
                    t.startsWith(">") ||
                    bulletRegex.matches(lines[i]) ||
                    orderedRegex.matches(lines[i]) ||
                    (t.contains('|') && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
                ) {
                    break
                }
                paraLines.add(lines[i].trimEnd())
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks.add(MarkdownBlock.Paragraph(parseInlines(paraLines.joinToString("\n"))))
            }
        }
        return blocks
    }

    private fun isTableSeparator(line: String): Boolean {
        val t = line.trim()
        if (!t.contains('|') || !t.contains('-')) return false
        return t.removePrefix("|").removeSuffix("|").split('|').all { cell ->
            val c = cell.trim()
            c.isNotEmpty() && c.all { it == '-' || it == ':' } && c.contains('-')
        }
    }

    private fun splitTableCells(line: String): List<String> {
        var s = line.trim()
        if (s.startsWith("|")) s = s.drop(1)
        if (s.endsWith("|")) s = s.dropLast(1)
        return s.split('|').map { it.trim() }
    }

    fun parseInlines(input: String): List<MarkdownInline> {
        if (input.isEmpty()) return emptyList()
        val result = mutableListOf<MarkdownInline>()
        val textBuf = StringBuilder()

        fun flushText() {
            if (textBuf.isNotEmpty()) {
                result.add(MarkdownInline.Text(textBuf.toString()))
                textBuf.clear()
            }
        }

        var idx = 0
        val len = input.length
        while (idx < len) {
            val ch = input[idx]

            // Escaped symbol
            if (ch == '\\' && idx + 1 < len) {
                val next = input[idx + 1]
                if (next == '(') {
                    val close = input.indexOf("\\)", startIndex = idx + 2)
                    if (close > idx + 2) {
                        val latex = input.substring(idx + 2, close).trim()
                        if (latex.isNotEmpty()) {
                            flushText()
                            result.add(MarkdownInline.Math(latex))
                            idx = close + 2
                            continue
                        }
                    }
                }
                if (next in charArrayOf('$', '*', '_', '`', '\\', '[', ']', '~')) {
                    textBuf.append(next)
                    idx += 2
                    continue
                }
            }

            // Inline code `...`
            if (ch == '`') {
                val close = input.indexOf('`', startIndex = idx + 1)
                if (close > idx + 1) {
                    flushText()
                    result.add(MarkdownInline.Code(input.substring(idx + 1, close)))
                    idx = close + 1
                    continue
                }
            }

            // Inline math $...$ (exclude currency-like leading/trailing spaces or digits-only)
            if (ch == '$' && idx + 1 < len && input[idx + 1] != '$') {
                val nextCh = input[idx + 1]
                if (!nextCh.isWhitespace()) {
                    var close = idx + 1
                    var foundClose = -1
                    while (close < len) {
                        if (input[close] == '\\' && close + 1 < len) {
                            close += 2
                            continue
                        }
                        if (input[close] == '\n') break
                        if (input[close] == '$' && (close == idx + 1 || !input[close - 1].isWhitespace())) {
                            if (close + 1 >= len || input[close + 1] != '$') {
                                foundClose = close
                                break
                            }
                        }
                        close++
                    }
                    if (foundClose > idx + 1) {
                        val latex = input.substring(idx + 1, foundClose).trim()
                        val looksLikeCurrencyOnly = latex.all { it.isDigit() || it == '.' || it == ',' }
                        if (latex.isNotEmpty() && !looksLikeCurrencyOnly) {
                            flushText()
                            result.add(MarkdownInline.Math(latex))
                            idx = foundClose + 1
                            continue
                        }
                    }
                }
            }

            // Markdown link [label](https://...)
            if (ch == '[') {
                val closeBracket = input.indexOf(']', startIndex = idx + 1)
                if (closeBracket > idx + 1 && closeBracket + 1 < len && input[closeBracket + 1] == '(') {
                    val closeParen = input.indexOf(')', startIndex = closeBracket + 2)
                    if (closeParen > closeBracket + 2) {
                        val label = input.substring(idx + 1, closeBracket)
                        val url = input.substring(closeBracket + 2, closeParen).trim()
                        if (url.startsWith("http://") || url.startsWith("https://")) {
                            flushText()
                            result.add(MarkdownInline.Link(label, url))
                            idx = closeParen + 1
                            continue
                        }
                    }
                }
            }

            // Bold **...**
            if (ch == '*' && idx + 1 < len && input[idx + 1] == '*') {
                val close = input.indexOf("**", startIndex = idx + 2)
                if (close > idx + 2) {
                    flushText()
                    result.add(MarkdownInline.Bold(parseInlines(input.substring(idx + 2, close))))
                    idx = close + 2
                    continue
                }
            }

            // Strikethrough ~~...~~
            if (ch == '~' && idx + 1 < len && input[idx + 1] == '~') {
                val close = input.indexOf("~~", startIndex = idx + 2)
                if (close > idx + 2) {
                    flushText()
                    result.add(MarkdownInline.Strike(parseInlines(input.substring(idx + 2, close))))
                    idx = close + 2
                    continue
                }
            }

            // Italic *...*
            if (ch == '*' && idx + 1 < len && !input[idx + 1].isWhitespace()) {
                val close = input.indexOf('*', startIndex = idx + 1)
                if (close > idx + 1 && !input[close - 1].isWhitespace()) {
                    flushText()
                    result.add(MarkdownInline.Italic(parseInlines(input.substring(idx + 1, close))))
                    idx = close + 1
                    continue
                }
            }

            textBuf.append(ch)
            idx++
        }
        flushText()
        return result
    }
}

private val AGENT_FILE_PATH_REGEX = Regex("^/api/agent/files/[A-Za-z0-9_-]+(?:\\?.*)?$")

fun isAgentFileApiPath(raw: String): Boolean =
    AGENT_FILE_PATH_REGEX.matches(raw.trim())

fun extractAgentFileId(raw: String): String? {
    val trimmed = raw.trim()
    if (!isAgentFileApiPath(trimmed)) return null
    return trimmed.removePrefix("/api/agent/files/").substringBefore('?').takeIf { it.isNotBlank() }
}

fun plainTextOf(inlines: List<MarkdownInline>): String = buildString {
    inlines.forEach { item ->
        when (item) {
            is MarkdownInline.Text -> append(item.value)
            is MarkdownInline.Code -> append(item.value)
            is MarkdownInline.Link -> append(item.label)
            is MarkdownInline.Math -> append(item.latex)
            is MarkdownInline.Bold -> append(plainTextOf(item.children))
            is MarkdownInline.Italic -> append(plainTextOf(item.children))
            is MarkdownInline.Strike -> append(plainTextOf(item.children))
        }
    }
}

fun computeTableColumnWidthsDp(
    headers: List<List<MarkdownInline>>,
    rows: List<List<List<MarkdownInline>>>,
    colCount: Int,
    availableWidthDp: Float
): List<Float> {
    fun estimateCellWidth(text: String): Float {
        var w = 24f
        text.forEach { ch ->
            w += if (ch.code > 0x2E7F) 13.5f else 7.8f
        }
        return w.coerceIn(76f, 220f)
    }
    val desired = (0 until colCount).map { c ->
        val headerW = estimateCellWidth(plainTextOf(headers.getOrNull(c).orEmpty()))
        val bodyW = rows.maxOfOrNull { row ->
            estimateCellWidth(plainTextOf(row.getOrNull(c).orEmpty()))
        } ?: 76f
        maxOf(headerW, bodyW)
    }
    val avail = availableWidthDp.coerceAtLeast(1f)
    val sumDesired = desired.sum().coerceAtLeast(1f)
    return if (sumDesired <= avail) {
        desired.map { avail * (it / sumDesired) }
    } else {
        desired
    }
}

sealed interface BareMathPart {
    data class Plain(val text: String) : BareMathPart
    data class Variable(
        val base: String,
        val modifier: String = "",
        val scripts: List<Pair<Char, String>>
    ) : BareMathPart
}

private val BARE_MATH_VAR_REGEX = Regex(
    """(?<![A-Za-z0-9_])([A-Za-z\u0391-\u03C9])([\u2070\u00B9\u00B2\u00B3\u2074-\u207F\u2032\u2033*]?)((?:_(?:\{[^}\s]{1,12}\}|[A-Za-z0-9+\-]{1,4})|\^(?:\{[^}\s]{1,12}\}|[+\-][0-9]|[A-Za-z0-9+\-*]{1,3})){1,2})(?![A-Za-z0-9_])"""
)
private val BARE_SCRIPT_PART_REGEX = Regex(
    """([_^])(?:\{([^}\s]{1,12})\}|([+\-][0-9]|[A-Za-z0-9+\-*]{1,4}))"""
)

fun splitBareMathParts(text: String): List<BareMathPart> {
    val out = mutableListOf<BareMathPart>()
    var cursor = 0
    for (m in BARE_MATH_VAR_REGEX.findAll(text)) {
        if (m.range.first > cursor) {
            out.add(BareMathPart.Plain(text.substring(cursor, m.range.first)))
        }
        val base = m.groupValues[1]
        val modifier = m.groupValues[2]
        val scriptSeq = m.groupValues[3]
        val scripts = BARE_SCRIPT_PART_REGEX.findAll(scriptSeq).map { sm ->
            val kind = sm.groupValues[1][0]
            val body = sm.groupValues[2].ifEmpty { sm.groupValues[3] }
            kind to body
        }.toList()
        if (scripts.isNotEmpty()) {
            out.add(BareMathPart.Variable(base = base, modifier = modifier, scripts = scripts))
        } else {
            out.add(BareMathPart.Plain(m.value))
        }
        cursor = m.range.last + 1
    }
    if (cursor < text.length) {
        out.add(BareMathPart.Plain(text.substring(cursor)))
    }
    return out
}
