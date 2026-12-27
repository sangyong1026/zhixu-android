package site.sangyong.zhixu.ui.paper

import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.SystemClock
import android.os.ext.SdkExtensions
import android.view.ActionMode
import android.view.ContextThemeWrapper
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.pdf.PdfDocument
import androidx.pdf.SandboxedPdfLoader
import androidx.pdf.view.Highlight
import androidx.pdf.view.PdfRect
import androidx.pdf.view.PdfView
import androidx.pdf.view.TextSelection
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.pdf.PdfColorFilterUtils
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import java.io.File

object JetpackPdfSupport {
    fun isSupported(): Boolean {
        if (Build.VERSION.SDK_INT >= 35) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            return SdkExtensions.getExtensionVersion(Build.VERSION_CODES.S) >= 13
        }
        return false
    }
}

internal fun normalizePdfRectToZhixu(
    left: Float,
    top: Float,
    right: Float,
    bottom: Float,
    pageWidth: Int,
    pageHeight: Int
): List<Float> {
    if (pageWidth <= 0 || pageHeight <= 0) return emptyList()
    val pw = pageWidth.toFloat()
    val ph = pageHeight.toFloat()
    val nx = (left / pw).coerceIn(0f, 1f)
    val ny = (top / ph).coerceIn(0f, 1f)
    val nr = (right / pw).coerceIn(nx, 1f)
    val nb = (bottom / ph).coerceIn(ny, 1f)
    val nw = (nr - nx).coerceAtLeast(0.002f).coerceAtMost(1f - nx)
    val nh = (nb - ny).coerceAtLeast(0.002f).coerceAtMost(1f - ny)
    return listOf(nx, ny, nw, nh)
}

internal fun denormalizeZhixuRectToPdf(
    norm: List<Float>,
    pageWidth: Int,
    pageHeight: Int
): RectF? {
    if (norm.size != 4 || pageWidth <= 0 || pageHeight <= 0) return null
    val pw = pageWidth.toFloat()
    val ph = pageHeight.toFloat()
    val l = (norm[0] * pw).coerceIn(0f, pw)
    val t = (norm[1] * ph).coerceIn(0f, ph)
    val r = ((norm[0] + norm[2]) * pw).coerceIn(l + 1f, pw.coerceAtLeast(l + 1f))
    val b = ((norm[1] + norm[3]) * ph).coerceIn(t + 1f, ph.coerceAtLeast(t + 1f))
    return RectF(l, t, r, b)
}

private const val MENU_ID_HIGHLIGHT = 0x7A01
private const val MENU_ID_ANNOTATE = 0x7A02
private const val MENU_ID_ASK_AI = 0x7A03

private fun highlightArgbFor(colorName: String): Int = when (colorName) {
    "blue" -> 0x70A8CCF5.toInt()
    "rose" -> 0x70F2B4BC.toInt()
    else -> 0x70F6DC73.toInt()
}

@RequiresApi(Build.VERSION_CODES.S)
@Composable
fun JetpackNativePdfView(
    pdfPath: String,
    currentPage: Int,
    programmaticPageNonce: Int,
    annotations: List<PaperAnnotationDto> = emptyList(),
    searchMatchRects: List<List<Float>> = emptyList(),
    searchMatchPage: Int = 1,
    effectiveFilter: PdfColorFilterMode = PdfColorFilterMode.ORIGINAL,
    requestedZoom: Float? = null,
    zoomRequestNonce: Int = 0,
    onPageCountLoaded: (Int) -> Unit = {},
    onVisiblePageChanged: (Int) -> Unit = {},
    onVisiblePageChangedWithTotal: ((page: Int, totalPages: Int) -> Unit)? = null,
    onZoomChanged: (Float) -> Unit = {},
    onQuickHighlight: ((page: Int, quote: String, rects: List<List<Float>>) -> Unit)? = null,
    onAnnotateSelection: ((page: Int, quote: String, rects: List<List<Float>>) -> Unit)? = null,
    onAskAiWithQuote: ((page: Int, quote: String) -> Unit)? = null,
    onUnsupportedOrError: (Throwable) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pdfLoader = remember(context.applicationContext) {
        SandboxedPdfLoader(context.applicationContext, Dispatchers.IO)
    }

    var pdfDocument by remember(pdfPath) { mutableStateOf<PdfDocument?>(null) }
    var pdfViewRef by remember { mutableStateOf<PdfView?>(null) }
    val pageSizes = remember(pdfPath) { mutableStateMapOf<Int, Pair<Int, Int>>() }

    val latestDoc by rememberUpdatedState(pdfDocument)
    val latestOnPageCountLoaded by rememberUpdatedState(onPageCountLoaded)
    val latestOnVisiblePageChanged by rememberUpdatedState(onVisiblePageChanged)
    val latestOnVisiblePageChangedWithTotal by rememberUpdatedState(onVisiblePageChangedWithTotal)
    val latestOnZoomChanged by rememberUpdatedState(onZoomChanged)
    val latestOnQuickHighlight by rememberUpdatedState(onQuickHighlight)
    val latestOnAnnotateSelection by rememberUpdatedState(onAnnotateSelection)
    val latestOnAskAiWithQuote by rememberUpdatedState(onAskAiWithQuote)
    val latestOnError by rememberUpdatedState(onUnsupportedOrError)

    val programmaticSuppressUntilMs = remember { longArrayOf(0L) }
    val lastReportedPage = remember(pdfPath) { intArrayOf(currentPage) }
    var lastAppliedDoc by remember { mutableStateOf<PdfDocument?>(null) }
    var lastHandledNonce by remember(pdfPath) { mutableStateOf(programmaticPageNonce) }
    var lastHandledZoomNonce by remember(pdfPath) { mutableStateOf(zoomRequestNonce) }

    LaunchedEffect(pdfPath) {
        pdfDocument = null
        lastAppliedDoc = null
        pageSizes.clear()
        programmaticSuppressUntilMs[0] = SystemClock.uptimeMillis() + 650L
        try {
            val file = File(pdfPath)
            val pdfUri = runCatching {
                FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            }.getOrElse { Uri.fromFile(file) }
            val doc = withTimeoutOrNull(5_000L) {
                pdfLoader.openDocument(pdfUri, null)
            }
            if (doc != null) {
                programmaticSuppressUntilMs[0] = SystemClock.uptimeMillis() + 650L
                latestOnPageCountLoaded(doc.pageCount.coerceAtLeast(1))
                pdfDocument = doc
            } else {
                latestOnError(IllegalStateException("SandboxedPdfLoader timed out"))
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            latestOnError(t)
        }
    }

    DisposableEffect(pdfDocument) {
        val doc = pdfDocument
        onDispose {
            runCatching { doc?.close() }
        }
    }

    // Ensure PageInfo dimensions are cached for all pages with annotations or active search matches, then push highlights.
    LaunchedEffect(pdfDocument, pdfViewRef, annotations, searchMatchRects, searchMatchPage) {
        val doc = pdfDocument ?: return@LaunchedEffect
        val total = doc.pageCount.coerceAtLeast(1)
        val neededPages0 = buildSet {
            annotations.forEach { ann ->
                val p0 = ann.page - 1
                if (p0 in 0 until total && (ann.rects.isNotEmpty() || ann.rect != null)) {
                    add(p0)
                }
            }
            val s0 = searchMatchPage - 1
            if (searchMatchRects.isNotEmpty() && s0 in 0 until total) {
                add(s0)
            }
        }
        val missingPages = neededPages0.filterNot { pageSizes.containsKey(it) }
        if (missingPages.isNotEmpty()) {
            val fetched = coroutineScope {
                missingPages.map { p0 ->
                    async(Dispatchers.IO) {
                        p0 to runCatching { doc.getPageInfo(p0) }.getOrNull()?.let { it.width to it.height }
                    }
                }.awaitAll()
            }
            fetched.forEach { (p0, size) ->
                if (size != null) pageSizes[p0] = size
            }
        }
        val view = pdfViewRef ?: return@LaunchedEffect
        val highlights = buildList {
            annotations.forEach { ann ->
                val p0 = ann.page - 1
                val size = pageSizes[p0] ?: return@forEach
                val colorArgb = highlightArgbFor(ann.color)
                ann.rects.forEach { r ->
                    denormalizeZhixuRectToPdf(r, size.first, size.second)?.let { rf ->
                        add(Highlight(PdfRect(p0, rf), colorArgb))
                    }
                }
                ann.rect?.let { r ->
                    denormalizeZhixuRectToPdf(r, size.first, size.second)?.let { rf ->
                        add(Highlight(PdfRect(p0, rf), colorArgb))
                    }
                }
            }
            val s0 = searchMatchPage - 1
            val sSize = pageSizes[s0]
            if (sSize != null && searchMatchRects.isNotEmpty()) {
                searchMatchRects.forEach { r ->
                    denormalizeZhixuRectToPdf(r, sSize.first, sSize.second)?.let { rf ->
                        add(Highlight(PdfRect(s0, rf), 0x80FF9800.toInt()))
                    }
                }
            }
        }
        view.setHighlights(highlights)
    }

    // Programmatic page jumps (TOC / search hits / annotations list / bottom nav buttons)
    LaunchedEffect(pdfDocument, programmaticPageNonce) {
        val doc = pdfDocument ?: return@LaunchedEffect
        val view = pdfViewRef ?: return@LaunchedEffect
        if (programmaticPageNonce != lastHandledNonce) {
            lastHandledNonce = programmaticPageNonce
            val clamped1 = currentPage.coerceIn(1, doc.pageCount.coerceAtLeast(1))
            val target0 = clamped1 - 1
            lastReportedPage[0] = clamped1
            programmaticSuppressUntilMs[0] = SystemClock.uptimeMillis() + 550L
            view.post {
                if (view.pdfDocument === doc) {
                    view.scrollToPage(target0)
                }
            }
        }
    }

    // Programmatic zoom requests (used by DeckPreviewSheet controls)
    LaunchedEffect(pdfDocument, zoomRequestNonce) {
        val doc = pdfDocument ?: return@LaunchedEffect
        val view = pdfViewRef ?: return@LaunchedEffect
        if (zoomRequestNonce != lastHandledZoomNonce && zoomRequestNonce > 0) {
            lastHandledZoomNonce = zoomRequestNonce
            requestedZoom?.let { z ->
                if (view.pdfDocument === doc) {
                    view.zoom = z.coerceIn(0.5f, 4.0f)
                }
            }
        }
    }

    if (pdfDocument == null) {
        Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
        }
        return
    }

    AndroidView(
        modifier = modifier.fillMaxSize().clipToBounds(),
        factory = { ctx ->
            val themedCtx = ContextThemeWrapper(
                ctx,
                com.google.android.material.R.style.Theme_Material3_DayNight_NoActionBar
            )
            val pdfView = PdfView(themedCtx).apply {
                minZoom = 0.5f
                maxZoom = 4.0f
                forcedFastScrollVisibility = false
                scrollStateChangedListener = object : PdfView.OnScrollStateChangedListener {
                    override fun onScrollStateChanged(x: Int, y: Int, isStable: Boolean) {
                        val doc = pdfDocument ?: return
                        if (SystemClock.uptimeMillis() < programmaticSuppressUntilMs[0]) return
                        val total = doc.pageCount.coerceAtLeast(1)
                        val visible = (firstVisiblePage + 1).coerceIn(1, total)
                        if (visible != lastReportedPage[0]) {
                            lastReportedPage[0] = visible
                            latestOnVisiblePageChanged(visible)
                            latestOnVisiblePageChangedWithTotal?.invoke(visible, total)
                        }
                        if (isStable) {
                            latestOnZoomChanged(zoom)
                        }
                    }
                }
                selectionActionModeCallback = object : PdfView.DefaultSelectionActionModeCallback(this) {
                    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
                        val baseCreated = super.onCreateActionMode(mode, menu)
                        if (latestOnQuickHighlight != null) {
                            menu.add(Menu.NONE, MENU_ID_HIGHLIGHT, 0, "高亮")
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                        }
                        if (latestOnAnnotateSelection != null) {
                            menu.add(Menu.NONE, MENU_ID_ANNOTATE, 1, "批注")
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                        }
                        if (latestOnAskAiWithQuote != null) {
                            menu.add(Menu.NONE, MENU_ID_ASK_AI, 2, "问 AI")
                                .setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
                        }
                        return baseCreated || menu.size() > 0
                    }

                    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
                        val itemId = item.itemId
                        if (itemId != MENU_ID_HIGHLIGHT && itemId != MENU_ID_ANNOTATE && itemId != MENU_ID_ASK_AI) {
                            return super.onActionItemClicked(mode, item)
                        }
                        val sel = currentSelection as? TextSelection
                        val quote = sel?.text?.trim().orEmpty()
                        val primaryPage0 = sel?.bounds?.firstOrNull()?.pageNum
                        if (quote.isEmpty() || primaryPage0 == null) {
                            clearSelection()
                            mode.finish()
                            return true
                        }
                        val pageBounds = sel.bounds.filter { it.pageNum == primaryPage0 }
                        clearSelection()
                        mode.finish()

                        val page1 = primaryPage0 + 1
                        if (itemId == MENU_ID_ASK_AI) {
                            latestOnAskAiWithQuote?.invoke(page1, quote)
                            return true
                        }

                        val emitRects: (Int, Int) -> Unit = { pw, ph ->
                            val normRects = pageBounds
                                .map { rect ->
                                    normalizePdfRectToZhixu(
                                        left = rect.pageRect.left,
                                        top = rect.pageRect.top,
                                        right = rect.pageRect.right,
                                        bottom = rect.pageRect.bottom,
                                        pageWidth = pw,
                                        pageHeight = ph
                                    )
                                }
                                .filter { it.size == 4 }
                                .take(120)
                            if (normRects.isNotEmpty()) {
                                if (itemId == MENU_ID_HIGHLIGHT) {
                                    latestOnQuickHighlight?.invoke(page1, quote, normRects)
                                } else {
                                    latestOnAnnotateSelection?.invoke(page1, quote, normRects)
                                }
                            }
                        }

                        val cached = pageSizes[primaryPage0]
                        if (cached != null) {
                            emitRects(cached.first, cached.second)
                        } else {
                            val doc = latestDoc
                            if (doc != null) {
                                scope.launch {
                                    val info = runCatching { doc.getPageInfo(primaryPage0) }.getOrNull()
                                    if (info != null) {
                                        pageSizes[primaryPage0] = info.width to info.height
                                        emitRects(info.width, info.height)
                                    }
                                }
                            }
                        }
                        return true
                    }
                }
                pdfViewRef = this
            }
            FrameLayout(themedCtx).apply {
                clipChildren = true
                clipToPadding = true
                addView(
                    pdfView,
                    FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }
        },
        update = { container ->
            val view = container.getChildAt(0) as PdfView
            pdfViewRef = view
            view.setBackgroundColor(PdfColorFilterUtils.pageSurfaceColor(effectiveFilter).toArgb())
            val matrixValues = PdfColorFilterUtils.colorMatrixValues(effectiveFilter)
            if (matrixValues != null) {
                val paint = Paint().apply {
                    colorFilter = ColorMatrixColorFilter(ColorMatrix(matrixValues))
                }
                view.setLayerType(View.LAYER_TYPE_HARDWARE, paint)
            } else {
                view.setLayerType(View.LAYER_TYPE_NONE, null)
            }

            val doc = pdfDocument
            if (doc != null && lastAppliedDoc !== doc) {
                lastAppliedDoc = doc
                lastReportedPage[0] = currentPage.coerceIn(1, doc.pageCount.coerceAtLeast(1))
                view.pdfDocument = doc
                view.forcedFastScrollVisibility = false
                if (currentPage > 1) {
                    val target0 = (currentPage - 1).coerceIn(0, (doc.pageCount - 1).coerceAtLeast(0))
                    programmaticSuppressUntilMs[0] = SystemClock.uptimeMillis() + 650L
                    view.post {
                        if (view.pdfDocument === doc) {
                            view.scrollToPage(target0)
                        }
                    }
                }
            }
        },
        onRelease = { container ->
            val view = container.getChildAt(0) as? PdfView
            view?.pdfDocument = null
            if (pdfViewRef === view) pdfViewRef = null
        }
    )
}
