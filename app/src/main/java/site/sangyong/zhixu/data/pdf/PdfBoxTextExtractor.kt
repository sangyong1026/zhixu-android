package site.sangyong.zhixu.data.pdf

import android.content.Context
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.interactive.documentnavigation.outline.PDOutlineItem
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.text.TextPosition
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Collections
import java.util.IdentityHashMap
import kotlin.coroutines.coroutineContext
import kotlin.math.max
import kotlin.math.min

data class PdfWordBox(
    val text: String,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val lineMidY: Float get() = (top + bottom) * 0.5f
}

data class PdfOutlineEntry(
    val title: String,
    val page: Int,
    val level: Int
)

data class PdfSearchHit(
    val page: Int,
    val matchCount: Int,
    val snippet: String
)

/**
 * Extracts normalized [0f..1f] word/character bounding boxes using Apache PDFBox-Android
 * so long-press text-selection highlights match zhixu/library/papers.py rect format across all Android versions.
 */
object PdfBoxTextExtractor {
    @Volatile
    private var initialized = false

    @Volatile
    private var appContext: Context? = null

    fun registerContext(context: Context) {
        appContext = context.applicationContext
    }

    fun ensureInitialized(context: Context) {
        appContext = context.applicationContext
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    private fun ensureInitializedIfRegistered() {
        val ctx = appContext ?: return
        if (!initialized) {
            ensureInitialized(ctx)
        }
    }

    suspend fun extractPageWords(pdfFile: File, pageNumber1Based: Int): List<PdfWordBox> =
        withContext(Dispatchers.IO) {
            if (!pdfFile.isFile) return@withContext emptyList()
            ensureInitializedIfRegistered()
            runCatching {
                PDDocument.load(pdfFile).use { document ->
                    if (pageNumber1Based !in 1..document.numberOfPages) return@withContext emptyList()
                    val pdPage = document.getPage(pageNumber1Based - 1)
                    val box = pdPage.cropBox ?: pdPage.mediaBox
                    val pageWidth = box.width.coerceAtLeast(1f)
                    val pageHeight = box.height.coerceAtLeast(1f)
                    val collected = mutableListOf<PdfWordBox>()

                    val stripper = object : PDFTextStripper() {
                        init {
                            sortByPosition = true
                            startPage = pageNumber1Based
                            endPage = pageNumber1Based
                        }

                        override fun writeString(text: String?, textPositions: MutableList<TextPosition>?) {
                            if (textPositions.isNullOrEmpty()) return
                            var buf = StringBuilder()
                            var minL = 1f
                            var minT = 1f
                            var maxR = 0f
                            var maxB = 0f

                            fun flushWord() {
                                val word = buf.toString().trim()
                                if (word.isNotEmpty() && maxR > minL && maxB > minT) {
                                    collected.add(PdfWordBox(word, minL, minT, maxR, maxB))
                                }
                                buf = StringBuilder()
                                minL = 1f; minT = 1f; maxR = 0f; maxB = 0f
                            }

                            for (tp in textPositions) {
                                val ch = tp.unicode ?: continue
                                if (ch.isBlank()) {
                                    flushWord()
                                    continue
                                }
                                val l = ((tp.xDirAdj - box.lowerLeftX) / pageWidth).coerceIn(0f, 1f)
                                val r = ((tp.xDirAdj - box.lowerLeftX + tp.widthDirAdj) / pageWidth).coerceIn(0f, 1f)
                                val b = (tp.yDirAdj / pageHeight).coerceIn(0f, 1f)
                                val h = (tp.heightDir.coerceAtLeast(6f) * 1.25f) / pageHeight
                                val t = (b - h).coerceIn(0f, 1f)

                                val isCjk = ch.any { c -> Character.UnicodeScript.of(c.code) == Character.UnicodeScript.HAN }
                                if (isCjk) {
                                    flushWord()
                                    collected.add(PdfWordBox(ch, l, t, r.coerceAtLeast(l + 0.005f), b.coerceAtLeast(t + 0.008f)))
                                } else {
                                    buf.append(ch)
                                    minL = min(minL, l)
                                    minT = min(minT, t)
                                    maxR = max(maxR, r)
                                    maxB = max(maxB, b)
                                }
                            }
                            flushWord()
                        }
                    }
                    stripper.getText(document)
                    collected
                }
            }.getOrDefault(emptyList())
        }

    /**
     * Converts a contiguous slice of selected PdfWordBox entries into:
     * 1) clean quote string
     * 2) line-merged normalized rectangles [x, y, width, height] compatible with papers.py (max 120 rects)
     */
    fun buildSelectionPayload(words: List<PdfWordBox>, startIdx: Int, endIdx: Int): Pair<String, List<List<Float>>> {
        if (words.isEmpty()) return "" to emptyList()
        val lo = min(startIdx, endIdx).coerceIn(0, words.lastIndex)
        val hi = max(startIdx, endIdx).coerceIn(0, words.lastIndex)
        val slice = words.subList(lo, hi + 1)
        val quote = buildString {
            slice.forEachIndexed { idx, w ->
                if (idx > 0) {
                    val prev = slice[idx - 1].text
                    val bothAscii = prev.lastOrNull()?.code?.let { it < 128 } == true &&
                        w.text.firstOrNull()?.code?.let { it < 128 } == true
                    if (bothAscii) append(' ')
                }
                append(w.text)
            }
        }.trim().take(5900)

        // Merge consecutive tokens on the same visual line into horizontal highlight bands
        val mergedRects = mutableListOf<List<Float>>()
        var curL = slice.first().left
        var curT = slice.first().top
        var curR = slice.first().right
        var curB = slice.first().bottom
        var curMid = slice.first().lineMidY

        for (i in 1 until slice.size) {
            val w = slice[i]
            val sameLine = kotlin.math.abs(w.lineMidY - curMid) <= 0.015f && (w.left - curR) <= 0.06f
            if (sameLine) {
                curL = min(curL, w.left)
                curT = min(curT, w.top)
                curR = max(curR, w.right)
                curB = max(curB, w.bottom)
                curMid = (curT + curB) * 0.5f
            } else {
                mergedRects.add(listOf(curL, curT, (curR - curL).coerceAtLeast(0.005f), (curB - curT).coerceAtLeast(0.008f)))
                curL = w.left; curT = w.top; curR = w.right; curB = w.bottom; curMid = w.lineMidY
            }
        }
        mergedRects.add(listOf(curL, curT, (curR - curL).coerceAtLeast(0.005f), (curB - curT).coerceAtLeast(0.008f)))

        return quote to mergedRects.take(120)
    }

    /**
     * Finds the word index under a normalized [0..1] tap/long-press point, using exact box hit first
     * and falling back to proximity within [toleranceX] / [toleranceY].
     */
    fun findWordIndexAt(
        words: List<PdfWordBox>,
        nx: Float,
        ny: Float,
        toleranceX: Float = 0.025f,
        toleranceY: Float = 0.020f
    ): Int {
        if (words.isEmpty()) return -1
        val exact = words.indexOfFirst { wb ->
            nx in wb.left..wb.right && ny in wb.top..wb.bottom
        }
        if (exact >= 0) return exact

        var bestIdx = -1
        var bestDistSq = Float.MAX_VALUE
        words.forEachIndexed { idx, wb ->
            if (nx in (wb.left - toleranceX)..(wb.right + toleranceX) &&
                ny in (wb.top - toleranceY)..(wb.bottom + toleranceY)
            ) {
                val cx = nx.coerceIn(wb.left, wb.right)
                val cy = ny.coerceIn(wb.top, wb.bottom)
                val dx = nx - cx
                val dy = ny - cy
                val dSq = dx * dx + dy * dy
                if (dSq < bestDistSq) {
                    bestDistSq = dSq
                    bestIdx = idx
                }
            }
        }
        return bestIdx
    }

    /**
     * Resolves the nearest word index when dragging a text selection handle, weighting vertical
     * distance more heavily so selection stays on the dragged line across gaps or margins.
     */
    fun findNearestWordForHandle(words: List<PdfWordBox>, nx: Float, ny: Float): Int {
        if (words.isEmpty()) return -1
        var bestIdx = -1
        var bestScore = Float.MAX_VALUE
        words.forEachIndexed { idx, wb ->
            val cx = nx.coerceIn(wb.left, wb.right)
            val cy = ny.coerceIn(wb.top, wb.bottom)
            val dx = nx - cx
            val dy = ny - cy
            val score = dy * dy * 9f + dx * dx
            if (score < bestScore) {
                bestScore = score
                bestIdx = idx
            }
        }
        return bestIdx
    }

    /**
     * Extracts PDF outline / bookmarks tree into a flattened list with nesting depth and 1-based page numbers.
     */
    suspend fun extractOutline(pdfFile: File): List<PdfOutlineEntry> = withContext(Dispatchers.IO) {
        if (!pdfFile.isFile) return@withContext emptyList()
        ensureInitializedIfRegistered()
        runCatching {
            PDDocument.load(pdfFile).use { document ->
                val root = document.documentCatalog?.documentOutline ?: return@withContext emptyList()
                val result = mutableListOf<PdfOutlineEntry>()
                val visited = Collections.newSetFromMap(IdentityHashMap<PDOutlineItem, Boolean>())

                fun walk(item: PDOutlineItem?, level: Int) {
                    var current = item
                    while (current != null && result.size < 500) {
                        if (!visited.add(current)) break
                        val title = current.title?.trim().orEmpty()
                        val pageIdx = runCatching {
                            current.findDestinationPage(document)?.let { pdPage ->
                                document.pages.indexOf(pdPage)
                            }
                        }.getOrNull()
                        if (title.isNotEmpty() && pageIdx != null && pageIdx >= 0) {
                            result.add(
                                PdfOutlineEntry(
                                    title = title.take(160),
                                    page = pageIdx + 1,
                                    level = level.coerceIn(0, 4)
                                )
                            )
                        }
                        if (level < 4 && result.size < 500) {
                            walk(current.firstChild, level + 1)
                        }
                        current = current.nextSibling
                    }
                }

                walk(root.firstChild, 0)
                result
            }
        }.getOrDefault(emptyList())
    }

    /**
     * Full-document case-insensitive keyword search across all PDF pages.
     */
    suspend fun searchDocument(pdfFile: File, query: String): List<PdfSearchHit> = withContext(Dispatchers.IO) {
        val needle = query.trim()
        if (needle.isEmpty() || !pdfFile.isFile) return@withContext emptyList()
        ensureInitializedIfRegistered()
        runCatching {
            PDDocument.load(pdfFile).use { document ->
                val total = document.numberOfPages
                val hits = mutableListOf<PdfSearchHit>()
                val stripper = PDFTextStripper().apply { sortByPosition = true }
                for (page in 1..total) {
                    coroutineContext.ensureActive()
                    stripper.startPage = page
                    stripper.endPage = page
                    val text = runCatching { stripper.getText(document) }.getOrDefault("")
                    val count = countCaseInsensitiveMatches(text, needle)
                    if (count > 0) {
                        hits.add(
                            PdfSearchHit(
                                page = page,
                                matchCount = count,
                                snippet = extractSearchSnippet(text, needle)
                            )
                        )
                    }
                }
                hits
            }
        }.getOrDefault(emptyList())
    }

    fun countCaseInsensitiveMatches(text: String, query: String): Int {
        val needle = query.trim()
        if (needle.isEmpty() || text.isEmpty()) return 0
        var count = 0
        var idx = 0
        while (true) {
            val found = text.indexOf(needle, startIndex = idx, ignoreCase = true)
            if (found < 0) break
            count++
            idx = found + needle.length
        }
        return count
    }

    fun extractSearchSnippet(pageText: String, query: String, radius: Int = 42): String {
        val normalized = pageText.replace(Regex("\\s+"), " ").trim()
        val needle = query.trim()
        if (normalized.isEmpty() || needle.isEmpty()) return ""
        val idx = normalized.indexOf(needle, ignoreCase = true)
        if (idx < 0) return normalized.take(radius * 2)
        val start = (idx - radius).coerceAtLeast(0)
        val end = (idx + needle.length + radius).coerceAtMost(normalized.length)
        return buildString {
            if (start > 0) append("…")
            append(normalized.substring(start, end))
            if (end < normalized.length) append("…")
        }
    }

    /**
     * Maps case-insensitive query hits inside a page's extracted PdfWordBox sequence
     * to line-merged normalized highlight rects [x, y, w, h].
     */
    fun findSearchMatchRects(words: List<PdfWordBox>, query: String): List<List<Float>> {
        val needle = query.replace(Regex("\\s+"), " ").trim()
        if (needle.isEmpty() || words.isEmpty()) return emptyList()

        val stream = StringBuilder()
        val charWordIdx = mutableListOf<Int>()
        words.forEachIndexed { idx, wb ->
            if (idx > 0) {
                val prev = words[idx - 1].text
                val bothAscii = prev.lastOrNull()?.code?.let { it < 128 } == true &&
                    wb.text.firstOrNull()?.code?.let { it < 128 } == true
                if (bothAscii) {
                    stream.append(' ')
                    charWordIdx.add(-1)
                }
            }
            wb.text.forEach { ch ->
                stream.append(ch)
                charWordIdx.add(idx)
            }
        }

        val haystack = stream.toString()
        val rects = mutableListOf<List<Float>>()
        var searchFrom = 0
        while (searchFrom < haystack.length && rects.size < 160) {
            val hitStart = haystack.indexOf(needle, startIndex = searchFrom, ignoreCase = true)
            if (hitStart < 0) break
            val hitEnd = hitStart + needle.length
            val matchedWordIndices = (hitStart until hitEnd)
                .map { charWordIdx[it] }
                .filter { it >= 0 }
                .distinct()
            if (matchedWordIndices.isNotEmpty()) {
                // Group contiguous word indices into visual-line merged rectangles
                val slice = matchedWordIndices.map { words[it] }
                var curL = slice.first().left
                var curT = slice.first().top
                var curR = slice.first().right
                var curB = slice.first().bottom
                var curMid = slice.first().lineMidY
                for (i in 1 until slice.size) {
                    val w = slice[i]
                    val sameLine = kotlin.math.abs(w.lineMidY - curMid) <= 0.015f && (w.left - curR) <= 0.06f
                    if (sameLine) {
                        curL = min(curL, w.left)
                        curT = min(curT, w.top)
                        curR = max(curR, w.right)
                        curB = max(curB, w.bottom)
                        curMid = (curT + curB) * 0.5f
                    } else {
                        rects.add(listOf(curL, curT, (curR - curL).coerceAtLeast(0.005f), (curB - curT).coerceAtLeast(0.008f)))
                        curL = w.left; curT = w.top; curR = w.right; curB = w.bottom; curMid = w.lineMidY
                    }
                }
                rects.add(listOf(curL, curT, (curR - curL).coerceAtLeast(0.005f), (curB - curT).coerceAtLeast(0.008f)))
            }
            searchFrom = hitEnd
        }
        return rects.take(160)
    }
}
