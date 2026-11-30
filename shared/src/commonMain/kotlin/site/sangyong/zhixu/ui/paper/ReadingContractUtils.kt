package site.sangyong.zhixu.ui.paper

import site.sangyong.zhixu.data.model.PaperAnnotationDto
import kotlin.math.abs

object ReadingContractUtils {
    private val allowedZoomBuckets = listOf(
        "fit" to 1.0f,
        "0.75" to 0.75f,
        "1" to 1.0f,
        "1.5" to 1.5f,
        "2" to 2.0f
    )

    /**
     * Quantize continuous pinch zoom to backend reading.py ZOOMS enum {'fit', '0.75', '1', '1.5', '2'}.
     */
    fun quantizeZoom(zoomFactor: Float, isFitWidth: Boolean): String {
        if (isFitWidth || zoomFactor in 0.96f..1.05f) return "fit"
        return allowedZoomBuckets
            .filter { it.first != "fit" }
            .minByOrNull { abs(it.second - zoomFactor) }
            ?.first ?: "fit"
    }

    /**
     * Mirror zhixu/library/papers.py annotation validation rules before network send.
     */
    fun validateAnnotation(
        page: Int,
        totalPages: Int,
        text: String,
        quote: String,
        rects: List<List<Float>>,
        rect: List<Float>?,
        color: String
    ): String? {
        if (page !in 1..totalPages) return "页码超出论文范围"
        if (color !in setOf("yellow", "blue", "rose")) return "不支持的标记颜色"
        if (rects.isNotEmpty() && (quote.isBlank() || text.isBlank())) {
            return "划词高亮需要填写简短批注内容"
        }
        if (text.isBlank() && rect == null) {
            return "请填写笔记或框选标记区域"
        }
        return null
    }

    /**
     * Export all annotations of a paper as clean Markdown grouped by ascending page number.
     */
    fun buildAnnotationsMarkdown(
        paperTitle: String,
        totalPages: Int,
        annotations: List<PaperAnnotationDto>
    ): String {
        val safeTitle = paperTitle.ifBlank { "论文批注" }
        return buildString {
            appendLine("# $safeTitle")
            appendLine()
            appendLine("> 共 ${totalPages.coerceAtLeast(1)} 页 · ${annotations.size} 条批注 · 导出自知序")
            appendLine()
            if (annotations.isEmpty()) {
                appendLine("_暂无个人批注。_")
            } else {
                annotations
                    .groupBy { it.page }
                    .entries
                    .sortedBy { it.key }
                    .forEach { (page, items) ->
                        appendLine("## 第 $page 页")
                        appendLine()
                        items.sortedBy { it.created }.forEach { ann ->
                            val colorName = colorLabel(ann.color)
                            val kindTag = when {
                                ann.rects.isNotEmpty() -> "划词高亮"
                                ann.rect != null -> "区域框选"
                                else -> "页笔记"
                            }
                            appendLine("- **[$kindTag · $colorName]**")
                            val cleanQuote = ann.quote.trim()
                            if (cleanQuote.isNotEmpty()) {
                                cleanQuote.lines().forEach { line ->
                                    appendLine("  > $line")
                                }
                            }
                            val cleanText = ann.text.trim()
                            if (cleanText.isNotEmpty()) {
                                appendLine("  ${cleanText.replace("\n", "\n  ")}")
                            }
                            appendLine()
                        }
                    }
            }
        }.trimEnd()
    }
}

fun colorLabel(colorName: String): String = when (colorName) {
    "blue" -> "天青蓝"
    "rose" -> "绯红"
    else -> "琥珀黄"
}
