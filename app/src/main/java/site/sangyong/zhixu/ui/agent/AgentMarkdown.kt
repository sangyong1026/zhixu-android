package site.sangyong.zhixu.ui.agent

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Lucide
import ru.noties.jlatexmath.JLatexMathDrawable
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif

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

    fun parse(raw: String): List<MarkdownBlock> {
        val text = raw.replace("\r\n", "\n")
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

private object LatexBitmapCache {
    private val cache = object : LruCache<String, Bitmap>(96) {}

    fun render(latex: String, textSizePx: Float, colorArgb: Int): Bitmap? {
        val clean = latex.trim()
        if (clean.isEmpty()) return null
        val key = "$clean|${textSizePx.toInt()}|$colorArgb"
        cache.get(key)?.let { return it }
        return runCatching {
            val drawable = JLatexMathDrawable.builder(clean)
                .textSize(textSizePx)
                .color(colorArgb)
                .padding(4)
                .build()
            val w = drawable.intrinsicWidth.coerceIn(1, 3600)
            val h = drawable.intrinsicHeight.coerceIn(1, 1600)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            drawable.setBounds(0, 0, w, h)
            drawable.draw(canvas)
            cache.put(key, bmp)
            bmp
        }.getOrNull()
    }
}

private val AGENT_FILE_PATH_REGEX = Regex("^/api/agent/files/[A-Za-z0-9_-]+(?:\\?.*)?$")

internal fun isAgentFileApiPath(raw: String): Boolean =
    AGENT_FILE_PATH_REGEX.matches(raw.trim())

internal fun extractAgentFileId(raw: String): String? {
    val trimmed = raw.trim()
    if (!isAgentFileApiPath(trimmed)) return null
    return trimmed.removePrefix("/api/agent/files/").substringBefore('?').takeIf { it.isNotBlank() }
}

internal fun plainTextOf(inlines: List<MarkdownInline>): String = buildString {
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

internal fun computeTableColumnWidthsDp(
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

@Composable
fun AgentMarkdownContent(
    markdown: String,
    modifier: Modifier = Modifier,
    baseTextStyle: TextStyle = MaterialTheme.typography.bodyMedium.copy(
        fontSize = 15.sp,
        lineHeight = 24.sp,
        color = ZhixuColors.InkPrimary
    ),
    allowExternalLinks: Boolean = true,
    onOpenAgentFile: ((String) -> Unit)? = null
) {
    val blocks = remember(markdown) { AgentMarkdownParser.parse(markdown) }
    val context = LocalContext.current
    val handleUrl: (String) -> Unit = { url ->
        if (allowExternalLinks) {
            if (isAgentFileApiPath(url) && onOpenAgentFile != null) {
                onOpenAgentFile(url.trim())
            } else {
                openExternalUrl(context, url)
            }
        }
    }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MarkdownBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> baseTextStyle.copy(
                                fontFamily = ZhixuSerif,
                                fontSize = 18.5.sp,
                                lineHeight = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                            2 -> baseTextStyle.copy(
                                fontFamily = ZhixuSerif,
                                fontSize = 16.5.sp,
                                lineHeight = 24.sp,
                                fontWeight = FontWeight.Bold
                            )
                            else -> baseTextStyle.copy(
                                fontSize = 15.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        RichInlineText(
                            inlines = block.inlines,
                            style = style,
                            onOpenUrl = handleUrl
                        )
                    }

                    is MarkdownBlock.Paragraph -> {
                        RichInlineText(
                            inlines = block.inlines,
                            style = baseTextStyle,
                            onOpenUrl = handleUrl
                        )
                    }

                    is MarkdownBlock.BulletList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { itemInlines ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        style = baseTextStyle.copy(fontWeight = FontWeight.Bold, color = ZhixuColors.CinnabarRed),
                                        modifier = Modifier.padding(top = 0.dp)
                                    )
                                    RichInlineText(
                                        inlines = itemInlines,
                                        style = baseTextStyle,
                                        modifier = Modifier.weight(1f),
                                        onOpenUrl = handleUrl
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.OrderedList -> {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            block.items.forEach { (num, itemInlines) ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "$num.",
                                        style = baseTextStyle.copy(fontWeight = FontWeight.SemiBold, color = ZhixuColors.CinnabarRed),
                                        modifier = Modifier.widthIn(min = 18.dp)
                                    )
                                    RichInlineText(
                                        inlines = itemInlines,
                                        style = baseTextStyle,
                                        modifier = Modifier.weight(1f),
                                        onOpenUrl = handleUrl
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.Blockquote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(ZhixuColors.PanelBg.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(2.5.dp)
                                    .fillMaxHeight()
                                    .background(ZhixuColors.CinnabarRed.copy(alpha = 0.75f), RoundedCornerShape(2.dp))
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                block.lines.forEach { lineInlines ->
                                    RichInlineText(
                                        inlines = lineInlines,
                                        style = baseTextStyle.copy(color = ZhixuColors.InkMuted),
                                        onOpenUrl = handleUrl
                                    )
                                }
                            }
                        }
                    }

                    is MarkdownBlock.CodeBlock -> {
                        MarkdownCodeCard(language = block.language, code = block.code)
                    }

                    is MarkdownBlock.MathBlock -> {
                        MarkdownMathBlock(latex = block.latex)
                    }

                    is MarkdownBlock.TableBlock -> {
                        MarkdownTable(
                            headers = block.headers,
                            rows = block.rows,
                            baseTextStyle = baseTextStyle,
                            onOpenUrl = handleUrl
                        )
                    }

                    MarkdownBlock.Divider -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .height(0.6.dp)
                                .background(ZhixuColors.Hairline)
                        )
                    }
                }
            }
        }
    }
}

internal sealed interface BareMathPart {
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

internal fun splitBareMathParts(text: String): List<BareMathPart> {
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

private fun hasInlineMath(inlines: List<MarkdownInline>): Boolean {
    for (item in inlines) {
        when (item) {
            is MarkdownInline.Math -> return true
            is MarkdownInline.Bold -> if (hasInlineMath(item.children)) return true
            is MarkdownInline.Italic -> if (hasInlineMath(item.children)) return true
            is MarkdownInline.Strike -> if (hasInlineMath(item.children)) return true
            else -> Unit
        }
    }
    return false
}

@Composable
internal fun RichInlineText(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    modifier: Modifier = Modifier,
    formatBareMathScripts: Boolean = false,
    onOpenUrl: (String) -> Unit = {}
) {
    val containsMath = remember(inlines) { hasInlineMath(inlines) }
    if (!containsMath) {
        RichInlineTextInner(
            inlines = inlines,
            style = style,
            modifier = modifier,
            formatBareMathScripts = formatBareMathScripts,
            maxMathWidthPx = Float.MAX_VALUE,
            onOpenUrl = onOpenUrl
        )
        return
    }

    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val maxMathWidthPx = with(density) {
            if (constraints.hasBoundedWidth) {
                (constraints.maxWidth.toFloat() - 4.dp.toPx()).coerceAtLeast(1f)
            } else {
                Float.MAX_VALUE
            }
        }
        RichInlineTextInner(
            inlines = inlines,
            style = style,
            modifier = Modifier,
            formatBareMathScripts = formatBareMathScripts,
            maxMathWidthPx = maxMathWidthPx,
            onOpenUrl = onOpenUrl
        )
    }
}

@Composable
private fun RichInlineTextInner(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    modifier: Modifier,
    formatBareMathScripts: Boolean,
    maxMathWidthPx: Float,
    onOpenUrl: (String) -> Unit
) {
    val density = LocalDensity.current
    val inlineTextPx = with(density) { (style.fontSize * 1.15f).toPx() }
    val colorArgb = style.color.toArgb()
    val maxMathKey = if (maxMathWidthPx.isFinite()) maxMathWidthPx.toInt() else Int.MAX_VALUE

    val inlineContentMap = remember(inlines, inlineTextPx, colorArgb, maxMathKey) {
        val map = mutableMapOf<String, InlineTextContent>()
        var mathIdx = 0
        fun collect(items: List<MarkdownInline>) {
            for (item in items) {
                when (item) {
                    is MarkdownInline.Math -> {
                        val bmp = LatexBitmapCache.render(item.latex, inlineTextPx, colorArgb)
                        if (bmp != null) {
                            val key = "math_${mathIdx++}"
                            val scale = if (maxMathWidthPx.isFinite() && bmp.width > maxMathWidthPx && maxMathWidthPx > 0f) {
                                maxMathWidthPx / bmp.width.toFloat()
                            } else {
                                1f
                            }
                            val widthSp = with(density) { (bmp.width * scale).toDp().toSp() }
                            val heightSp = with(density) { (bmp.height * scale).toDp().toSp() }
                            map[key] = InlineTextContent(
                                Placeholder(
                                    width = widthSp,
                                    height = heightSp,
                                    placeholderVerticalAlign = PlaceholderVerticalAlign.Center
                                )
                            ) {
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = item.latex,
                                    contentScale = ContentScale.FillBounds,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                    is MarkdownInline.Bold -> collect(item.children)
                    is MarkdownInline.Italic -> collect(item.children)
                    is MarkdownInline.Strike -> collect(item.children)
                    else -> Unit
                }
            }
        }
        collect(inlines)
        map
    }

    val cinnabarRed = ZhixuColors.CinnabarRed
    val panelBg = ZhixuColors.PanelBg
    val annotated = remember(inlines, inlineContentMap, formatBareMathScripts, style.fontSize, cinnabarRed, panelBg) {
        var mathIdx = 0
        val scriptSize = (
            if (style.fontSize != androidx.compose.ui.unit.TextUnit.Unspecified) {
                style.fontSize.value * 0.74f
            } else {
                9.5f
            }
        ).sp
        fun AnnotatedString.Builder.appendItems(items: List<MarkdownInline>) {
            for (item in items) {
                when (item) {
                    is MarkdownInline.Text -> if (formatBareMathScripts) {
                        for (part in splitBareMathParts(item.value)) {
                            when (part) {
                                is BareMathPart.Plain -> append(part.text)
                                is BareMathPart.Variable -> {
                                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                                        append(part.base)
                                    }
                                    if (part.modifier.isNotEmpty()) {
                                        append(part.modifier)
                                    }
                                    for ((kind, body) in part.scripts) {
                                        withStyle(
                                            SpanStyle(
                                                fontSize = scriptSize,
                                                baselineShift = if (kind == '^') {
                                                    BaselineShift.Superscript
                                                } else {
                                                    BaselineShift.Subscript
                                                }
                                            )
                                        ) {
                                            append(body)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        append(item.value)
                    }
                    is MarkdownInline.Bold -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        appendItems(item.children)
                    }
                    is MarkdownInline.Italic -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        appendItems(item.children)
                    }
                    is MarkdownInline.Strike -> withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough)) {
                        appendItems(item.children)
                    }
                    is MarkdownInline.Code -> if (isAgentFileApiPath(item.value)) {
                        val targetPath = item.value.trim()
                        val link = LinkAnnotation.Url(
                            url = targetPath,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = cinnabarRed,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            ),
                            linkInteractionListener = { onOpenUrl(targetPath) }
                        )
                        withLink(link) {
                            append("下载结果文件 ↗")
                        }
                    } else {
                        withStyle(
                            SpanStyle(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 13.sp,
                                background = panelBg,
                                color = cinnabarRed
                            )
                        ) {
                            append(" ${item.value} ")
                        }
                    }
                    is MarkdownInline.Link -> {
                        val link = LinkAnnotation.Url(
                            url = item.url,
                            styles = TextLinkStyles(
                                style = SpanStyle(
                                    color = cinnabarRed,
                                    textDecoration = TextDecoration.Underline,
                                    fontWeight = FontWeight.Medium
                                )
                            ),
                            linkInteractionListener = { onOpenUrl(item.url) }
                        )
                        withLink(link) {
                            append(item.label)
                        }
                    }
                    is MarkdownInline.Math -> {
                        val bmp = LatexBitmapCache.render(item.latex, inlineTextPx, colorArgb)
                        if (bmp != null) {
                            val key = "math_${mathIdx++}"
                            appendInlineContent(key, alternateText = item.latex)
                        } else {
                            withStyle(
                                SpanStyle(
                                    fontFamily = FontFamily.Monospace,
                                    background = panelBg
                                )
                            ) {
                                append(item.latex)
                            }
                        }
                    }
                }
            }
        }

        buildAnnotatedString {
            appendItems(inlines)
        }
    }

    Text(
        text = annotated,
        style = style,
        inlineContent = inlineContentMap,
        modifier = modifier
    )
}

@Composable
private fun MarkdownCodeCard(language: String, code: String) {
    val clipboard = LocalClipboardManager.current
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.5.dp, shape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZhixuColors.PanelBg)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkMuted
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable { clipboard.setText(AnnotatedString(code)) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(Lucide.Copy, contentDescription = "复制代码", modifier = Modifier.size(12.dp), tint = ZhixuColors.InkMuted)
                    Text("复制", fontSize = 11.sp, color = ZhixuColors.InkMuted)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(10.dp)
            ) {
                Text(
                    text = code,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.5.sp,
                    lineHeight = 18.sp,
                    color = ZhixuColors.InkPrimary
                )
            }
        }
    }
}

@Composable
private fun MarkdownMathBlock(latex: String) {
    val density = LocalDensity.current
    val textSizePx = with(density) { 17.sp.toPx() }
    val colorArgb = ZhixuColors.InkPrimary.toArgb()
    val bmp = remember(latex, textSizePx, colorArgb) {
        LatexBitmapCache.render(latex, textSizePx, colorArgb)
    }

    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.5.dp, shape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            if (bmp != null) {
                val wDp = with(density) { bmp.width.toDp() }
                val hDp = with(density) { bmp.height.toDp() }
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = latex,
                    modifier = Modifier.size(width = wDp, height = hDp)
                )
            } else {
                Text(
                    text = latex,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    color = ZhixuColors.InkPrimary
                )
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<List<MarkdownInline>>,
    rows: List<List<List<MarkdownInline>>>,
    baseTextStyle: TextStyle,
    onOpenUrl: (String) -> Unit
) {
    val colCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0).coerceAtLeast(1)
    val shape = RoundedCornerShape(12.dp)
    Surface(
        shape = shape,
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
        shadowElevation = 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .shadow(1.5.dp, shape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availWidthDp = maxWidth.value
            val colWidths = remember(headers, rows, colCount, availWidthDp) {
                computeTableColumnWidthsDp(headers, rows, colCount, availWidthDp)
            }
            val tableWidth = colWidths.sum().dp

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Column(modifier = Modifier.width(tableWidth)) {
                    Row(
                        modifier = Modifier
                            .width(tableWidth)
                            .background(ZhixuColors.PanelBg),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        for (c in 0 until colCount) {
                            val cell = headers.getOrNull(c) ?: emptyList()
                            Box(
                                modifier = Modifier
                                    .width(colWidths[c].dp)
                                    .padding(horizontal = 12.dp, vertical = 9.dp)
                            ) {
                                RichInlineText(
                                    inlines = cell,
                                    style = baseTextStyle.copy(fontSize = 12.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold),
                                    onOpenUrl = onOpenUrl
                                )
                            }
                        }
                    }
                    rows.forEachIndexed { rIdx, row ->
                        Box(
                            modifier = Modifier
                                .width(tableWidth)
                                .height(0.6.dp)
                                .background(ZhixuColors.Hairline)
                        )
                        Row(
                            modifier = Modifier
                                .width(tableWidth)
                                .background(if (rIdx % 2 == 1) ZhixuColors.PaperBg else ZhixuColors.SheetWhite),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (c in 0 until colCount) {
                                val cell = row.getOrNull(c) ?: emptyList()
                                Box(
                                    modifier = Modifier
                                        .width(colWidths[c].dp)
                                        .padding(horizontal = 12.dp, vertical = 9.dp)
                                ) {
                                    RichInlineText(
                                        inlines = cell,
                                        style = baseTextStyle.copy(fontSize = 12.5.sp, lineHeight = 18.sp),
                                        onOpenUrl = onOpenUrl
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun openExternalUrl(context: android.content.Context, url: String) {
    runCatching {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    }
}
