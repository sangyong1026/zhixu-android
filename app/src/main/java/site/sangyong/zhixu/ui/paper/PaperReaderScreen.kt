package site.sangyong.zhixu.ui.paper

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.composables.icons.lucide.Bookmark
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.FileCheck
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Highlighter
import com.composables.icons.lucide.List
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import site.sangyong.zhixu.core.theme.LocalZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuPalette
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.pdf.NativePdfDocument
import site.sangyong.zhixu.data.pdf.PdfColorFilterUtils
import site.sangyong.zhixu.data.pdf.PdfWordBox
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import java.io.File
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PaperReaderScreen(
    viewModel: PaperReaderViewModel,
    onAskAiWithPage: (paperId: String, title: String, totalPages: Int, currentPage: Int) -> Unit = { _, _, _, _ -> },
    onAskAiWithQuote: (paperId: String, title: String, totalPages: Int, currentPage: Int, quote: String) -> Unit = { _, _, _, _, _ -> },
    onAskAiWithAnnotation: (paperId: String, title: String, annotation: PaperAnnotationDto) -> Unit = { _, _, _ -> },
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val density = LocalDensity.current
    val view = LocalView.current
    val context = LocalContext.current

    DisposableEffect(view, appSettings.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = appSettings.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    var showAnnotationsSheet by remember { mutableStateOf(false) }
    var showTocSheet by remember { mutableStateOf(false) }
    var showSearchBar by remember { mutableStateOf(false) }
    var showSearchHitsSheet by remember { mutableStateOf(false) }
    var pageJumpInput by remember(state.currentPage) { mutableStateOf(state.currentPage.toString()) }
    var showComposerSheet by remember { mutableStateOf(false) }
    var composerMode by remember { mutableStateOf(AnnotationComposerMode.HIGHLIGHT) }
    var composerColor by remember(appSettings.defaultHighlightColor) {
        mutableStateOf(appSettings.defaultHighlightColor)
    }
    var composerNote by remember { mutableStateOf("") }
    var composerQuote by remember { mutableStateOf("") }
    var composerRects by remember { mutableStateOf<List<List<Float>>>(emptyList()) }
    var composerBoxRect by remember { mutableStateOf<List<Float>?>(null) }
    var composerValidationErr by remember { mutableStateOf<String?>(null) }

    fun openComposer(
        mode: AnnotationComposerMode,
        quote: String = "",
        rects: List<List<Float>> = emptyList(),
        boxRect: List<Float>? = null
    ) {
        composerMode = mode
        composerColor = appSettings.defaultHighlightColor
        composerQuote = quote
        composerRects = rects
        composerBoxRect = boxRect
        composerNote = ""
        composerValidationErr = null
        showComposerSheet = true
    }

    val pdfDoc = remember(state.localPdfPath) {
        state.localPdfPath?.let { path -> runCatching { NativePdfDocument(File(path)) }.getOrNull() }
    }
    DisposableEffect(pdfDoc) {
        onDispose { pdfDoc?.close() }
    }

    val effectiveFilter = PdfColorFilterUtils.resolveEffectiveMode(appSettings.pdfColorFilterMode, ZhixuColors.IsDark)
    val pageColorFilter = remember(effectiveFilter) { PdfColorFilterUtils.colorFilterFor(effectiveFilter) }
    val pageSurfaceBg = PdfColorFilterUtils.pageSurfaceColor(effectiveFilter)

    val pageAspects = remember(state.localPdfPath) { mutableStateMapOf<Int, Float>() }
    val noOpDoubleClick = remember {
        object : DoubleClickToZoomListener {
            override suspend fun onDoubleClick(state: ZoomableState, centroid: Offset) = Unit
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        // 1. Compact Top Bar (48dp)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZhixuIconButton(
                icon = Lucide.ChevronLeft,
                contentDescription = "返回",
                onClick = onBack
            )
            Column(modifier = Modifier.weight(1f).padding(end = 4.dp)) {
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = state.syncStatusText.ifBlank { if (state.isOffline) "已离线" else "云端进度同步" },
                    fontSize = 11.sp,
                    color = if (state.isOffline) ZhixuColors.LiveGreen else ZhixuColors.InkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            CompactTopAction(
                icon = Lucide.Search,
                contentDescription = "全文搜索",
                tint = if (showSearchBar) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                onClick = {
                    val next = !showSearchBar
                    showSearchBar = next
                    if (!next) viewModel.clearSearch()
                }
            )

            CompactTopAction(
                icon = if (state.isOffline) Lucide.FileCheck else Lucide.Download,
                contentDescription = if (state.isOffline) "取消离线缓存" else "缓存离线",
                tint = if (state.isOffline) ZhixuColors.LiveGreen else ZhixuColors.InkMuted,
                enabled = !state.isDownloadingOffline,
                onClick = viewModel::toggleOffline
            )

            CompactTopAction(
                icon = if (state.bookmarked) Lucide.BookmarkCheck else Lucide.Bookmark,
                contentDescription = if (state.bookmarked) "取消收藏" else "收藏书签",
                tint = if (state.bookmarked) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                onClick = viewModel::toggleBookmark
            )

            CompactTopAction(
                icon = Lucide.Sparkles,
                contentDescription = "带着当前页问 AI",
                tint = ZhixuColors.CinnabarRed,
                onClick = { onAskAiWithPage(state.paperId, state.title, state.totalPages, state.currentPage) }
            )

            ZhixuLightButton(
                onClick = { showAnnotationsSheet = true },
                softBackground = true,
                chromeHeight = 32.dp,
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Icon(Lucide.FileText, contentDescription = null, modifier = Modifier.size(13.dp))
                Text("${state.annotations.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        ZhixuHairline()

        // Collapsible Full-Text Search Bar
        if (showSearchBar) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZhixuColors.PanelBg)
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = ZhixuColors.SheetWhite,
                    border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                    modifier = Modifier
                        .weight(1f)
                        .height(36.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Lucide.Search, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(14.dp))
                        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                            if (state.searchQuery.isEmpty()) {
                                Text("搜索论文关键词（中英文）…", fontSize = 12.5.sp, color = ZhixuColors.InkSubtle)
                            }
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearchQuery,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.sp,
                                    color = ZhixuColors.InkPrimary
                                ),
                                cursorBrush = SolidColor(ZhixuColors.CinnabarRed),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (state.isSearching) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(13.dp),
                                strokeWidth = 1.8.dp,
                                color = ZhixuColors.CinnabarRed
                            )
                        } else if (state.searchQuery.isNotBlank()) {
                            val badge = if (state.searchHits.isEmpty()) {
                                "0 页"
                            } else {
                                val pos = (state.activeSearchHitIndex + 1).coerceIn(1, state.searchHits.size)
                                "$pos/${state.searchHits.size} 页"
                            }
                            Text(
                                text = badge,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (state.searchHits.isNotEmpty()) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .clickable(enabled = state.searchHits.isNotEmpty()) { showSearchHitsSheet = true }
                                    .padding(horizontal = 4.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                CompactTopAction(
                    icon = Lucide.ChevronUp,
                    contentDescription = "上一命中页",
                    enabled = state.searchHits.isNotEmpty(),
                    tint = ZhixuColors.InkPrimary,
                    onClick = viewModel::prevSearchHit
                )
                CompactTopAction(
                    icon = Lucide.ChevronDown,
                    contentDescription = "下一命中页",
                    enabled = state.searchHits.isNotEmpty(),
                    tint = ZhixuColors.InkPrimary,
                    onClick = viewModel::nextSearchHit
                )
                if (state.searchHits.isNotEmpty()) {
                    ZhixuLightButton(
                        onClick = { showSearchHitsSheet = true },
                        chromeHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 8.dp)
                    ) {
                        Text("列表", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                CompactTopAction(
                    icon = Lucide.X,
                    contentDescription = "关闭搜索",
                    tint = ZhixuColors.InkMuted,
                    onClick = {
                        showSearchBar = false
                        viewModel.clearSearch()
                    }
                )
            }
            ZhixuHairline()
        }

        // Active Selection / Box Mode Banner
        if (state.isSelectionMode || state.isBoxMarkMode) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZhixuColors.RedWash)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (state.isSelectionMode) {
                        if (state.selectionAnchorIdx == null) "可双指放大定位，再点击起点和终点词汇划词"
                        else "已选中词段，可直接问 AI 或写批注"
                    } else "在论文页面上拖动框选重点区域",
                    fontSize = 12.sp,
                    color = ZhixuColors.CinnabarRed,
                    modifier = Modifier.weight(1f)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (state.isSelectionMode && state.selectionAnchorIdx != null) {
                        ZhixuLightButton(
                            onClick = {
                                val (quote, _) = viewModel.buildSelectedQuoteAndRects()
                                if (quote.isNotEmpty()) {
                                    val curPage = state.currentPage
                                    viewModel.clearSelection()
                                    onAskAiWithQuote(state.paperId, state.title, state.totalPages, curPage, quote)
                                }
                            },
                            activeTint = true,
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 9.dp)
                        ) {
                            Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(12.dp))
                            Text("问 AI", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        ZhixuPrimaryButton(
                            onClick = {
                                val (quote, rects) = viewModel.buildSelectedQuoteAndRects()
                                if (quote.isNotEmpty() && rects.isNotEmpty()) {
                                    openComposer(
                                        mode = AnnotationComposerMode.HIGHLIGHT,
                                        quote = quote,
                                        rects = rects
                                    )
                                }
                            },
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text("存批注", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    ZhixuLightButton(
                        onClick = viewModel::clearSelection,
                        chromeHeight = 32.dp,
                        contentPadding = PaddingValues(horizontal = 9.dp)
                    ) {
                        Text("取消", fontSize = 12.sp)
                    }
                }
            }
            ZhixuHairline()
        }

        if (state.error != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ZhixuColors.RedWash)
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(15.dp))
                    Text(state.error!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                }
                ZhixuIconButton(icon = Lucide.X, contentDescription = "关闭", tint = ZhixuColors.CinnabarRed, onClick = viewModel::dismissError)
            }
            ZhixuHairline()
        }

        // 2. Native PDF Page Viewport (Horizontal Paging vs Vertical Continuous Scrolling)
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZhixuColors.CanvasBg)
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(360)
            val totalPages = (pdfDoc?.pageCount ?: state.totalPages).coerceAtLeast(1)

            if (state.isLoading || pdfDoc == null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(8.dp),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = pageSurfaceBg,
                        border = BorderStroke(1.dp, ZhixuColors.Hairline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .aspectRatio(0.72f)
                    ) {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        }
                    }
                }
            } else {
                when (appSettings.pdfPagingMode) {
                    PdfPagingMode.HORIZONTAL -> {
                        val pagerState = rememberPagerState(
                            initialPage = (state.currentPage - 1).coerceIn(0, totalPages - 1),
                            pageCount = { totalPages }
                        )
                        val pageZoomFractions = remember(state.localPdfPath) { mutableStateMapOf<Int, Float>() }
                        val activeZoomFraction = pageZoomFractions[pagerState.currentPage] ?: 0f
                        val isCurrentPageZoomed = activeZoomFraction > 0.04f

                        LaunchedEffect(activeZoomFraction) {
                            viewModel.onZoomChanged(1.0f + activeZoomFraction * 3.0f)
                        }

                        LaunchedEffect(pagerState) {
                            snapshotFlow { pagerState.settledPage }
                                .distinctUntilChanged()
                                .collect { settled ->
                                    viewModel.onVisiblePageChanged(settled + 1)
                                }
                        }

                        LaunchedEffect(state.programmaticPageNonce) {
                            if (state.programmaticPageNonce > 0) {
                                val targetIdx = (state.currentPage - 1).coerceIn(0, totalPages - 1)
                                if (pagerState.currentPage != targetIdx) {
                                    pagerState.animateScrollToPage(targetIdx)
                                }
                            }
                        }

                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            pageSpacing = 10.dp,
                            userScrollEnabled = !state.isBoxMarkMode && !isCurrentPageZoomed,
                            modifier = Modifier.fillMaxSize()
                        ) { pageIdx ->
                            val pageNumber = pageIdx + 1
                            val pageZoom = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 4.0f))
                            val pageScroll = rememberScrollState()
                            val isZoomed = (pageZoom.zoomFraction ?: 0f) > 0.08f
                            val renderWidth = appSettings.pdfRenderQuality.computeRenderWidth(viewportWidthPx, isZoomed)

                            LaunchedEffect(pageZoom.zoomFraction) {
                                pageZoomFractions[pageIdx] = pageZoom.zoomFraction ?: 0f
                            }

                            LaunchedEffect(pagerState.currentPage) {
                                if (pagerState.currentPage != pageIdx) {
                                    pageScroll.scrollTo(0)
                                    runCatching { pageZoom.resetZoom(snap()) }
                                    pageZoomFractions[pageIdx] = 0f
                                }
                            }

                            val bitmap by produceState<Bitmap?>(initialValue = null, pdfDoc, pageIdx, renderWidth) {
                                value = if (pageIdx in 0 until pdfDoc.pageCount) {
                                    runCatching { pdfDoc.renderPage(pageIdx, renderWidth) }.getOrNull()
                                } else null
                            }
                            val aspect = pageAspects[pageIdx] ?: 0.72f
                            LaunchedEffect(pdfDoc, pageIdx) {
                                if (!pageAspects.containsKey(pageIdx)) {
                                    pageAspects[pageIdx] = pdfDoc.getPageAspectRatio(pageIdx)
                                }
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .zoomable(
                                        state = pageZoom,
                                        enabled = !state.isBoxMarkMode,
                                        onDoubleClick = if (state.isSelectionMode) noOpDoubleClick else DoubleClickToZoomListener.cycle()
                                    )
                                    .verticalScroll(pageScroll)
                                    .padding(8.dp),
                                contentAlignment = Alignment.TopCenter
                            ) {
                                PaperPdfPageCanvas(
                                    pageNumber = pageNumber,
                                    bitmap = bitmap,
                                    fallbackAspectRatio = aspect,
                                    colorFilter = pageColorFilter,
                                    pageSurfaceColor = pageSurfaceBg,
                                    pageAnnotations = state.annotations.filter { it.page == pageNumber },
                                    searchMatchRects = if (pageNumber == state.currentPage) state.currentPageSearchRects else emptyList(),
                                    pageWords = if (pageNumber == state.currentPage) state.pageWords else emptyList(),
                                    isActiveSelectionPage = state.isSelectionMode && pageNumber == state.currentPage,
                                    isSelectionMode = state.isSelectionMode,
                                    isBoxMarkMode = state.isBoxMarkMode,
                                    selectionAnchorIdx = state.selectionAnchorIdx,
                                    selectionEndIdx = state.selectionEndIdx,
                                    onTapWordIndex = viewModel::onTapWordIndex,
                                    onActivatePageForSelection = { viewModel.onVisiblePageChanged(pageNumber) },
                                    onSelectAnnotation = viewModel::selectAnnotation,
                                    onCommitBoxRect = { box ->
                                        viewModel.onVisiblePageChanged(pageNumber)
                                        viewModel.setPendingBoxRect(box)
                                        openComposer(mode = AnnotationComposerMode.RECT_BOX, boxRect = box)
                                    }
                                )
                            }
                        }
                    }

                    PdfPagingMode.VERTICAL_CONTINUOUS -> {
                        val lazyListState = rememberLazyListState(
                            initialFirstVisibleItemIndex = (state.currentPage - 1).coerceIn(0, totalPages - 1)
                        )
                        val continuousZoom = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 4.0f))
                        val isZoomed = (continuousZoom.zoomFraction ?: 0f) > 0.08f
                        val renderWidth = appSettings.pdfRenderQuality.computeRenderWidth(viewportWidthPx, isZoomed)

                        LaunchedEffect(continuousZoom.zoomFraction) {
                            val zf = continuousZoom.zoomFraction ?: 0f
                            viewModel.onZoomChanged(1.0f + zf * 3.0f)
                        }

                        LaunchedEffect(lazyListState) {
                            snapshotFlow {
                                val info = lazyListState.layoutInfo
                                val visible = info.visibleItemsInfo
                                if (visible.isEmpty()) return@snapshotFlow null
                                val centerY = (info.viewportStartOffset + info.viewportEndOffset) / 2f
                                visible.minByOrNull { item ->
                                    abs((item.offset + item.size / 2f) - centerY)
                                }?.index?.plus(1)
                            }
                                .mapNotNull { it }
                                .distinctUntilChanged()
                                .collect { visiblePage ->
                                    viewModel.onVisiblePageChanged(visiblePage)
                                }
                        }

                        LaunchedEffect(state.programmaticPageNonce) {
                            if (state.programmaticPageNonce > 0) {
                                lazyListState.animateScrollToItem((state.currentPage - 1).coerceIn(0, totalPages - 1))
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zoomable(
                                    state = continuousZoom,
                                    enabled = !state.isBoxMarkMode,
                                    onDoubleClick = if (state.isSelectionMode) noOpDoubleClick else DoubleClickToZoomListener.cycle()
                                )
                        ) {
                            LazyColumn(
                                state = lazyListState,
                                userScrollEnabled = !state.isBoxMarkMode,
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(8.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                items(totalPages, key = { it }) { pageIdx ->
                                    val pageNumber = pageIdx + 1
                                    val bitmap by produceState<Bitmap?>(initialValue = null, pdfDoc, pageIdx, renderWidth) {
                                        value = if (pageIdx in 0 until pdfDoc.pageCount) {
                                            runCatching { pdfDoc.renderPage(pageIdx, renderWidth) }.getOrNull()
                                        } else null
                                    }
                                    val aspect = pageAspects[pageIdx] ?: 0.72f
                                    LaunchedEffect(pdfDoc, pageIdx) {
                                        if (!pageAspects.containsKey(pageIdx)) {
                                            pageAspects[pageIdx] = pdfDoc.getPageAspectRatio(pageIdx)
                                        }
                                    }

                                    PaperPdfPageCanvas(
                                        pageNumber = pageNumber,
                                        bitmap = bitmap,
                                        fallbackAspectRatio = aspect,
                                        colorFilter = pageColorFilter,
                                        pageSurfaceColor = pageSurfaceBg,
                                        pageAnnotations = state.annotations.filter { it.page == pageNumber },
                                        searchMatchRects = if (pageNumber == state.currentPage) state.currentPageSearchRects else emptyList(),
                                        pageWords = if (pageNumber == state.currentPage) state.pageWords else emptyList(),
                                        isActiveSelectionPage = state.isSelectionMode && pageNumber == state.currentPage,
                                        isSelectionMode = state.isSelectionMode,
                                        isBoxMarkMode = state.isBoxMarkMode,
                                        selectionAnchorIdx = state.selectionAnchorIdx,
                                        selectionEndIdx = state.selectionEndIdx,
                                        onTapWordIndex = viewModel::onTapWordIndex,
                                        onActivatePageForSelection = { viewModel.onVisiblePageChanged(pageNumber) },
                                        onSelectAnnotation = viewModel::selectAnnotation,
                                        onCommitBoxRect = { box ->
                                            viewModel.onVisiblePageChanged(pageNumber)
                                            viewModel.setPendingBoxRect(box)
                                            openComposer(mode = AnnotationComposerMode.RECT_BOX, boxRect = box)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating card when user taps an existing annotation
            val selectedAnn = state.selectedAnnotation
            if (selectedAnn != null) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ZhixuColors.PaperBg,
                    border = BorderStroke(1.dp, ZhixuColors.ButtonBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(12.dp)
                        .fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("第 ${selectedAnn.page} 页批注", style = MaterialTheme.typography.titleSmall)
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                ZhixuLightButton(
                                    onClick = {
                                        viewModel.selectAnnotation(null)
                                        onAskAiWithAnnotation(state.paperId, state.title, selectedAnn)
                                    },
                                    activeTint = true,
                                    chromeHeight = 30.dp,
                                    contentPadding = PaddingValues(horizontal = 8.dp)
                                ) {
                                    Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(12.dp))
                                    Text("问 AI", fontSize = 11.5.sp)
                                }
                                ZhixuIconButton(
                                    icon = Lucide.Trash2,
                                    contentDescription = "删除批注",
                                    tint = ZhixuColors.CinnabarRed,
                                    onClick = { viewModel.deleteAnnotation(selectedAnn.id) }
                                )
                                ZhixuIconButton(
                                    icon = Lucide.X,
                                    contentDescription = "关闭",
                                    tint = ZhixuColors.InkMuted,
                                    onClick = { viewModel.selectAnnotation(null) }
                                )
                            }
                        }
                        if (selectedAnn.quote.isNotBlank()) {
                            Text(
                                text = "“${selectedAnn.quote}”",
                                fontSize = 12.sp,
                                fontStyle = FontStyle.Italic,
                                color = ZhixuColors.InkMuted
                            )
                        }
                        if (selectedAnn.text.isNotBlank()) {
                            Text(text = selectedAnn.text, fontSize = 13.sp, color = ZhixuColors.InkPrimary)
                        }
                    }
                }
            }
        }

        // 3. Bottom Bar (Paging + Quick Highlight/Annotate Actions)
        ZhixuHairline()
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZhixuColors.PanelBg)
                .padding(horizontal = 8.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ZhixuLightButton(
                onClick = { viewModel.goToPage(state.currentPage - 1) },
                enabled = state.currentPage > 1,
                chromeHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Lucide.ChevronLeft, contentDescription = null, modifier = Modifier.size(14.dp))
                Text("上页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            ZhixuLightButton(
                onClick = {
                    pageJumpInput = state.currentPage.toString()
                    showTocSheet = true
                },
                softBackground = true,
                chromeHeight = 36.dp,
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) {
                Icon(Lucide.List, contentDescription = "目录与跳页", modifier = Modifier.size(13.dp))
                Text(
                    text = "${state.currentPage} / ${state.totalPages}",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                ZhixuLightButton(
                    onClick = {
                        if (state.pageWords.isNotEmpty()) {
                            viewModel.toggleSelectionMode()
                        } else {
                            openComposer(mode = AnnotationComposerMode.PAGE_NOTE)
                        }
                    },
                    activeTint = state.isSelectionMode,
                    chromeHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 9.dp)
                ) {
                    Icon(Lucide.Highlighter, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text(if (state.isSelectionMode) "选词中" else "划词批注", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                ZhixuLightButton(
                    onClick = { viewModel.goToPage(state.currentPage + 1) },
                    enabled = state.currentPage < state.totalPages,
                    chromeHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text("下页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(14.dp))
                }
            }
        }
    }

    // Annotations List & Mode Picker Sheet
    if (showAnnotationsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showAnnotationsSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("批注与笔记（${state.annotations.size}）", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                        if (state.annotations.isNotEmpty()) {
                            ZhixuLightButton(
                                onClick = {
                                    val md = ReadingContractUtils.buildAnnotationsMarkdown(
                                        paperTitle = state.title,
                                        totalPages = state.totalPages,
                                        annotations = state.annotations
                                    )
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val safeBase = state.title.replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_-]+"), "_").trim('_').ifBlank { "paper_notes" }.take(32)
                                    val outFile = File(dir, "${safeBase}_批注.md")
                                    outFile.writeText(md)
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                                    val intent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/markdown"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "${state.title} 批注导出")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(intent, "分享批注 Markdown"))
                                },
                                chromeHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("导出 MD", fontSize = 11.5.sp)
                            }
                        }
                        ZhixuLightButton(
                            onClick = {
                                showAnnotationsSheet = false
                                viewModel.toggleBoxMarkMode()
                            },
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("框选", fontSize = 11.5.sp) }
                        ZhixuLightButton(
                            onClick = {
                                showAnnotationsSheet = false
                                openComposer(mode = AnnotationComposerMode.PAGE_NOTE)
                            },
                            activeTint = true,
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 8.dp)
                        ) { Text("页笔记", fontSize = 11.5.sp) }
                    }
                }

                if (state.annotations.isEmpty()) {
                    Text("暂无个人批注。可用「划词批注」、「区域框选」或「记页笔记」同步保存到知序账号。", style = MaterialTheme.typography.bodySmall)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(state.annotations, key = { it.id }) { ann ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.SheetWhite,
                                border = BorderStroke(1.dp, ZhixuColors.Hairline),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        viewModel.goToPage(ann.page)
                                        viewModel.selectAnnotation(ann)
                                        showAnnotationsSheet = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "第 ${ann.page} 页 · ${colorLabel(ann.color)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        ZhixuLightButton(
                                            onClick = {
                                                showAnnotationsSheet = false
                                                onAskAiWithAnnotation(state.paperId, state.title, ann)
                                            },
                                            activeTint = true,
                                            chromeHeight = 28.dp,
                                            contentPadding = PaddingValues(horizontal = 8.dp)
                                        ) {
                                            Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(12.dp))
                                            Text("问 AI", fontSize = 11.sp)
                                        }
                                    }
                                    if (ann.quote.isNotBlank()) {
                                        Text("“${ann.quote}”", fontSize = 12.sp, fontStyle = FontStyle.Italic, color = ZhixuColors.InkMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                    if (ann.text.isNotBlank()) {
                                        Text(ann.text, fontSize = 13.sp, color = ZhixuColors.InkPrimary)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Annotation Composer Sheet
    if (showComposerSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showComposerSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = when (composerMode) {
                        AnnotationComposerMode.HIGHLIGHT -> "保存划词高亮与批注"
                        AnnotationComposerMode.RECT_BOX -> "保存区域框选标记"
                        AnnotationComposerMode.PAGE_NOTE -> "新增第 ${state.currentPage} 页笔记"
                    },
                    style = MaterialTheme.typography.titleMedium
                )

                if (composerQuote.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ZhixuColors.PanelBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "“$composerQuote”",
                            fontSize = 12.sp,
                            fontStyle = FontStyle.Italic,
                            color = ZhixuColors.InkMuted,
                            modifier = Modifier.padding(10.dp),
                            maxLines = 4,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("颜色：", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                    listOf("yellow" to Color(0xFFF6DC73), "blue" to Color(0xFFA8CCF5), "rose" to Color(0xFFF2B4BC)).forEach { (id, hex) ->
                        val selected = composerColor == id
                        Surface(
                            shape = CircleShape,
                            color = if (selected) ZhixuColors.SheetWhite else ZhixuColors.PanelBg,
                            border = BorderStroke(1.dp, if (selected) ZhixuColors.InkPrimary else Color.Transparent),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { composerColor = id }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(Modifier.size(12.dp).clip(CircleShape).background(hex))
                                Text(colorLabel(id), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = composerNote,
                    onValueChange = { composerNote = it; composerValidationErr = null },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2,
                    maxLines = 4,
                    label = { Text(if (composerMode == AnnotationComposerMode.HIGHLIGHT) "批注内容（必填，与网页端同步）" else "批注或笔记内容") },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    )
                )

                if (composerValidationErr != null) {
                    Text(composerValidationErr!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                }

                ZhixuPrimaryButton(
                    onClick = {
                        val err = ReadingContractUtils.validateAnnotation(
                            page = state.currentPage,
                            totalPages = state.totalPages,
                            text = composerNote,
                            quote = composerQuote,
                            rects = composerRects,
                            rect = composerBoxRect,
                            color = composerColor
                        )
                        if (err != null) {
                            composerValidationErr = err
                        } else {
                            viewModel.saveNewAnnotation(
                                mode = composerMode,
                                color = composerColor,
                                noteText = composerNote,
                                quote = composerQuote,
                                rects = composerRects,
                                boxRect = composerBoxRect,
                                onDone = { showComposerSheet = false }
                            )
                        }
                    },
                    fillWidth = true
                ) {
                    Text("保存并同步到账号", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }

    // TOC & Page Jump Sheet
    if (showTocSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showTocSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("目录与快速跳页", style = MaterialTheme.typography.titleMedium)
                    Text("共 ${state.totalPages} 页", style = MaterialTheme.typography.bodySmall)
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Lucide.Eye, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(14.dp))
                        Text("阅读护眼滤镜", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkMuted)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        PdfColorFilterMode.entries.forEach { mode ->
                            val selected = appSettings.pdfColorFilterMode == mode
                            Surface(
                                shape = RoundedCornerShape(9.dp),
                                color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                                border = BorderStroke(0.7.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(9.dp))
                                    .clickable { viewModel.setPdfColorFilterMode(mode) }
                            ) {
                                Text(
                                    text = mode.label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = pageJumpInput,
                        onValueChange = { raw -> pageJumpInput = raw.filter { it.isDigit() }.take(4) },
                        singleLine = true,
                        label = { Text("输入目标页码 (1–${state.totalPages})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(
                            onGo = {
                                val target = pageJumpInput.toIntOrNull()
                                if (target != null) {
                                    viewModel.goToPage(target)
                                    showTocSheet = false
                                }
                            }
                        ),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZhixuColors.CinnabarRed,
                            unfocusedBorderColor = ZhixuColors.ButtonBorder,
                            focusedContainerColor = ZhixuColors.SheetWhite,
                            unfocusedContainerColor = ZhixuColors.SheetWhite,
                            focusedTextColor = ZhixuColors.InkPrimary,
                            unfocusedTextColor = ZhixuColors.InkPrimary,
                            cursorColor = ZhixuColors.CinnabarRed
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    ZhixuPrimaryButton(
                        onClick = {
                            val target = pageJumpInput.toIntOrNull()
                            if (target != null) {
                                viewModel.goToPage(target)
                                showTocSheet = false
                            }
                        },
                        enabled = pageJumpInput.toIntOrNull() != null,
                        chromeHeight = 46.dp
                    ) {
                        Text("跳转", fontWeight = FontWeight.SemiBold)
                    }
                }

                ZhixuHairline()

                when {
                    state.isOutlineLoading -> {
                        Box(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed, modifier = Modifier.size(24.dp))
                        }
                    }
                    state.outline.isEmpty() -> {
                        Text(
                            text = "该 PDF 文件未内置书签目录，可使用上方页码框直接跳转到任意页。",
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 360.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            itemsIndexed(state.outline, key = { idx, item -> "${idx}_${item.page}_${item.title}" }) { _, entry ->
                                val isCurSection = entry.page == state.currentPage
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isCurSection) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
                                    border = BorderStroke(0.6.dp, if (isCurSection) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            viewModel.goToPage(entry.page)
                                            showTocSheet = false
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(
                                                start = (12 + entry.level * 14).dp,
                                                end = 12.dp,
                                                top = 10.dp,
                                                bottom = 10.dp
                                            ),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = entry.title,
                                            fontSize = if (entry.level == 0) 13.5.sp else 12.5.sp,
                                            fontWeight = if (entry.level == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isCurSection) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f).padding(end = 8.dp)
                                        )
                                        Text(
                                            text = "P.${entry.page}",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isCurSection) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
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

    // Search Hits Sheet
    if (showSearchHitsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSearchHitsSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "搜索结果“${state.searchQuery.trim()}”（共 ${state.searchHits.size} 页）",
                    style = MaterialTheme.typography.titleMedium
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(state.searchHits, key = { _, hit -> hit.page }) { idx, hit ->
                        val active = idx == state.activeSearchHitIndex
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (active) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
                            border = BorderStroke(0.7.dp, if (active) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    viewModel.jumpToSearchHit(idx)
                                    showSearchHitsSheet = false
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "第 ${hit.page} 页 · ${hit.matchCount} 处匹配",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                )
                                Text(
                                    text = hit.snippet,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = ZhixuColors.InkMuted,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactTopAction(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color = ZhixuColors.InkPrimary,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(width = 36.dp, height = 44.dp)
            .clip(RoundedCornerShape(9.dp))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) tint else ZhixuColors.InkSubtle,
            modifier = Modifier.size(18.dp)
        )
    }
}

@Composable
private fun PaperPdfPageCanvas(
    pageNumber: Int,
    bitmap: Bitmap?,
    fallbackAspectRatio: Float,
    colorFilter: ColorFilter?,
    pageSurfaceColor: Color,
    pageAnnotations: List<PaperAnnotationDto>,
    searchMatchRects: List<List<Float>>,
    pageWords: List<PdfWordBox>,
    isActiveSelectionPage: Boolean,
    isSelectionMode: Boolean,
    isBoxMarkMode: Boolean,
    selectionAnchorIdx: Int?,
    selectionEndIdx: Int?,
    onTapWordIndex: (Int) -> Unit,
    onActivatePageForSelection: () -> Unit,
    onSelectAnnotation: (PaperAnnotationDto?) -> Unit,
    onCommitBoxRect: (List<Float>) -> Unit
) {
    var dragStartNorm by remember(pageNumber) { mutableStateOf<Offset?>(null) }
    var dragEndNorm by remember(pageNumber) { mutableStateOf<Offset?>(null) }
    val palette = LocalZhixuColors.current

    if (bitmap == null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = pageSurfaceColor,
            border = BorderStroke(1.dp, ZhixuColors.Hairline),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(fallbackAspectRatio.coerceIn(0.45f, 1.8f))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
            }
        }
        return
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = pageSurfaceColor,
        border = BorderStroke(1.dp, ZhixuColors.Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(bitmap.width.toFloat() / bitmap.height.toFloat())
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "论文第 $pageNumber 页",
                contentScale = ContentScale.FillBounds,
                colorFilter = colorFilter,
                modifier = Modifier.fillMaxSize()
            )

            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(pageNumber, isSelectionMode, isBoxMarkMode, isActiveSelectionPage, pageWords, pageAnnotations) {
                        if (isBoxMarkMode) {
                            detectDragGestures(
                                onDragStart = { start ->
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    val pt = Offset((start.x / w).coerceIn(0f, 1f), (start.y / h).coerceIn(0f, 1f))
                                    dragStartNorm = pt
                                    dragEndNorm = pt
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val w = size.width.toFloat().coerceAtLeast(1f)
                                    val h = size.height.toFloat().coerceAtLeast(1f)
                                    dragEndNorm = Offset((change.position.x / w).coerceIn(0f, 1f), (change.position.y / h).coerceIn(0f, 1f))
                                },
                                onDragEnd = {
                                    val s = dragStartNorm
                                    val e = dragEndNorm
                                    if (s != null && e != null && abs(e.x - s.x) > 0.03f && abs(e.y - s.y) > 0.02f) {
                                        val l = min(s.x, e.x)
                                        val t = min(s.y, e.y)
                                        val r = max(s.x, e.x)
                                        val b = max(s.y, e.y)
                                        onCommitBoxRect(listOf(l, t, r - l, b - t))
                                    }
                                    dragStartNorm = null
                                    dragEndNorm = null
                                }
                            )
                        } else {
                            detectTapGestures { tap ->
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val nx = tap.x / w
                                val ny = tap.y / h

                                if (isSelectionMode) {
                                    if (!isActiveSelectionPage) {
                                        onActivatePageForSelection()
                                    } else {
                                        var hitIdx = pageWords.indexOfFirst { wb ->
                                            nx in wb.left..wb.right && ny in wb.top..wb.bottom
                                        }
                                        if (hitIdx < 0) {
                                            var bestDist = Float.MAX_VALUE
                                            pageWords.forEachIndexed { idx, wb ->
                                                if (nx in (wb.left - 0.018f)..(wb.right + 0.018f) &&
                                                    ny in (wb.top - 0.018f)..(wb.bottom + 0.018f)
                                                ) {
                                                    val cx = (wb.left + wb.right) * 0.5f
                                                    val cy = (wb.top + wb.bottom) * 0.5f
                                                    val d = (nx - cx) * (nx - cx) + (ny - cy) * (ny - cy)
                                                    if (d < bestDist) {
                                                        bestDist = d
                                                        hitIdx = idx
                                                    }
                                                }
                                            }
                                        }
                                        if (hitIdx >= 0) onTapWordIndex(hitIdx)
                                    }
                                } else {
                                    val hitAnn = pageAnnotations.firstOrNull { ann ->
                                        val inRects = ann.rects.any { r ->
                                            r.size == 4 && nx in r[0]..(r[0] + r[2]) && ny in r[1]..(r[1] + r[3])
                                        }
                                        val inBox = ann.rect?.let { r ->
                                            r.size == 4 && nx in r[0]..(r[0] + r[2]) && ny in r[1]..(r[1] + r[3])
                                        } ?: false
                                        inRects || inBox
                                    }
                                    onSelectAnnotation(hitAnn)
                                }
                            }
                        }
                    }
            ) {
                val cw = size.width
                val ch = size.height

                // Draw saved annotations
                pageAnnotations.forEach { ann ->
                    val (fillColor, strokeColor) = annotationColors(ann.color, palette)
                    ann.rects.forEach { r ->
                        if (r.size == 4) {
                            drawRect(
                                color = fillColor,
                                topLeft = Offset(r[0] * cw, r[1] * ch),
                                size = Size(r[2] * cw, r[3] * ch)
                            )
                        }
                    }
                    ann.rect?.let { r ->
                        if (r.size == 4) {
                            drawRect(
                                color = fillColor.copy(alpha = 0.25f),
                                topLeft = Offset(r[0] * cw, r[1] * ch),
                                size = Size(r[2] * cw, r[3] * ch)
                            )
                            drawRect(
                                color = strokeColor,
                                topLeft = Offset(r[0] * cw, r[1] * ch),
                                size = Size(r[2] * cw, r[3] * ch),
                                style = Stroke(
                                    width = 4f,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                )
                            )
                        }
                    }
                }

                // Draw search hit highlights on the active page
                searchMatchRects.forEach { r ->
                    if (r.size == 4) {
                        val tl = Offset(r[0] * cw, r[1] * ch)
                        val sz = Size(r[2] * cw, r[3] * ch)
                        drawRect(color = Color(0x66FF9800), topLeft = tl, size = sz)
                        drawRect(color = Color(0xFFE65100), topLeft = tl, size = sz, style = Stroke(width = 2.5f))
                    }
                }

                // Draw active word selection range
                if (isActiveSelectionPage && selectionAnchorIdx != null && pageWords.isNotEmpty()) {
                    val a = selectionAnchorIdx
                    val b = selectionEndIdx ?: a
                    val lo = min(a, b).coerceIn(0, pageWords.lastIndex)
                    val hi = max(a, b).coerceIn(0, pageWords.lastIndex)
                    for (i in lo..hi) {
                        val wb = pageWords[i]
                        drawRect(
                            color = palette.highlightYellow,
                            topLeft = Offset(wb.left * cw, wb.top * ch),
                            size = Size((wb.right - wb.left) * cw, (wb.bottom - wb.top) * ch)
                        )
                    }
                }

                // Draw active drag box
                val s = dragStartNorm
                val e = dragEndNorm
                if (s != null && e != null) {
                    val l = min(s.x, e.x) * cw
                    val t = min(s.y, e.y) * ch
                    val w = abs(e.x - s.x) * cw
                    val h = abs(e.y - s.y) * ch
                    drawRect(
                        color = palette.highlightBlue,
                        topLeft = Offset(l, t),
                        size = Size(w, h)
                    )
                    drawRect(
                        color = palette.highlightBlueBorder,
                        topLeft = Offset(l, t),
                        size = Size(w, h),
                        style = Stroke(width = 4f)
                    )
                }
            }
        }
    }
}

private fun annotationColors(colorName: String, palette: ZhixuPalette): Pair<Color, Color> = when (colorName) {
    "blue" -> palette.highlightBlue to palette.highlightBlueBorder
    "rose" -> palette.highlightRose to palette.highlightRoseBorder
    else -> palette.highlightYellow to palette.highlightYellowBorder
}

fun colorLabel(colorName: String): String = when (colorName) {
    "blue" -> "天青蓝"
    "rose" -> "绯红"
    else -> "琥珀黄"
}
