package site.sangyong.zhixu.ui.agent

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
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
import site.sangyong.zhixu.core.platform.getCachedPlatformLatexImage
import site.sangyong.zhixu.core.platform.rememberPlatformUrlOpener
import site.sangyong.zhixu.core.platform.renderPlatformLatexImage
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif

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
    val openPlatformUrl = rememberPlatformUrlOpener()
    val handleUrl: (String) -> Unit = remember(allowExternalLinks, onOpenAgentFile, openPlatformUrl) {
        { url ->
            if (allowExternalLinks) {
                if (isAgentFileApiPath(url) && onOpenAgentFile != null) {
                    onOpenAgentFile(url.trim())
                } else {
                    openPlatformUrl(url)
                }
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
fun RichInlineText(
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

    val uniqueLatex = remember(inlines) {
        val out = linkedSetOf<String>()
        fun collectLatex(items: List<MarkdownInline>) {
            for (item in items) {
                when (item) {
                    is MarkdownInline.Math -> out.add(item.latex)
                    is MarkdownInline.Bold -> collectLatex(item.children)
                    is MarkdownInline.Italic -> collectLatex(item.children)
                    is MarkdownInline.Strike -> collectLatex(item.children)
                    else -> Unit
                }
            }
        }
        collectLatex(inlines)
        out.toList()
    }

    val cachedBitmaps = remember(uniqueLatex, inlineTextPx, colorArgb) {
        buildMap<String, ImageBitmap> {
            uniqueLatex.forEach { tex ->
                getCachedPlatformLatexImage(tex, inlineTextPx, colorArgb)?.let { put(tex, it) }
            }
        }
    }
    val resolvedBitmaps by produceState(
        initialValue = cachedBitmaps,
        uniqueLatex,
        inlineTextPx,
        colorArgb
    ) {
        val missing = uniqueLatex.filterNot { value.containsKey(it) }
        if (missing.isNotEmpty()) {
            val rendered = withContext(Dispatchers.Default) {
                buildMap<String, ImageBitmap> {
                    missing.forEach { tex ->
                        renderPlatformLatexImage(tex, inlineTextPx, colorArgb)?.let { put(tex, it) }
                    }
                }
            }
            if (rendered.isNotEmpty()) {
                value = value + rendered
            }
        }
    }

    val inlineContentMap = remember(inlines, resolvedBitmaps, maxMathKey) {
        val map = mutableMapOf<String, InlineTextContent>()
        var mathIdx = 0
        fun collect(items: List<MarkdownInline>) {
            for (item in items) {
                when (item) {
                    is MarkdownInline.Math -> {
                        val bmp = resolvedBitmaps[item.latex]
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
                                    bitmap = bmp,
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
    val annotated = remember(inlines, inlineContentMap, resolvedBitmaps, formatBareMathScripts, style.fontSize, cinnabarRed, panelBg) {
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
                        val bmp = resolvedBitmaps[item.latex]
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
    val haptic = LocalHapticFeedback.current
    var copied by remember(code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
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
                val copyTint = if (copied) ZhixuColors.LiveGreen else ZhixuColors.InkMuted
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            clipboard.setText(AnnotatedString(code))
                            copied = true
                        }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = if (copied) Lucide.Check else Lucide.Copy,
                        contentDescription = if (copied) "已复制" else "复制代码",
                        modifier = Modifier.size(12.dp),
                        tint = copyTint
                    )
                    Text(
                        text = if (copied) "已复制" else "复制",
                        fontSize = 11.sp,
                        fontWeight = if (copied) FontWeight.SemiBold else FontWeight.Normal,
                        color = copyTint
                    )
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
    val cached = remember(latex, textSizePx, colorArgb) {
        getCachedPlatformLatexImage(latex, textSizePx, colorArgb)
    }
    val bmp by produceState(initialValue = cached, latex, textSizePx, colorArgb) {
        if (value == null) {
            value = withContext(Dispatchers.Default) {
                renderPlatformLatexImage(latex, textSizePx, colorArgb)
            }
        }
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
            val resolvedBmp = bmp
            if (resolvedBmp != null) {
                val wDp = with(density) { resolvedBmp.width.toDp() }
                val hDp = with(density) { resolvedBmp.height.toDp() }
                Image(
                    bitmap = resolvedBmp,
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
