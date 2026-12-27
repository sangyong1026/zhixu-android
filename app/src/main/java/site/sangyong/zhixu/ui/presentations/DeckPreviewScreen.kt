package site.sangyong.zhixu.ui.presentations

import android.graphics.Bitmap
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.snap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.ZoomableState
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuReadingProgressBar
import site.sangyong.zhixu.data.pdf.NativePdfDocument
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import site.sangyong.zhixu.ui.paper.JetpackNativePdfView
import site.sangyong.zhixu.ui.paper.JetpackPdfSupport
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Pure native PdfRenderer preview screen for exported HTML decks and standalone PDF notes (zero WebView).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeckPreviewScreen(
    title: String,
    pdfFilePath: String,
    appSettings: AppSettings = AppSettings(),
    onBack: () -> Unit
) {
    var jetpackPdfFailed by remember(pdfFilePath) { mutableStateOf(false) }
    val useJetpackNativePdf = JetpackPdfSupport.isSupported() && !jetpackPdfFailed
    val pdfDoc = remember(pdfFilePath, useJetpackNativePdf) {
        if (!useJetpackNativePdf) {
            runCatching { NativePdfDocument(File(pdfFilePath)) }.getOrNull()
        } else {
            null
        }
    }
    DisposableEffect(pdfDoc) {
        onDispose { pdfDoc?.close() }
    }

    val view = LocalView.current
    DisposableEffect(view, appSettings.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = appSettings.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    val scope = rememberCoroutineScope()
    var jetpackPageCount by remember(pdfFilePath) { mutableIntStateOf(1) }
    val totalPages = (if (useJetpackNativePdf) jetpackPageCount else (pdfDoc?.pageCount ?: 1)).coerceAtLeast(1)
    var currentPage by remember(pdfFilePath) { mutableIntStateOf(1) }
    var programmaticNonce by remember(pdfFilePath) { mutableIntStateOf(0) }
    var requestedZoom by remember(pdfFilePath) { mutableStateOf<Float?>(null) }
    var zoomRequestNonce by remember(pdfFilePath) { mutableIntStateOf(0) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPageJumpSheet by remember { mutableStateOf(false) }
    var activeZoomState by remember(pdfFilePath) { mutableStateOf<ZoomableState?>(null) }
    val density = LocalDensity.current
    val pageAspects = remember(pdfFilePath) { mutableStateMapOf<Int, Float>() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZhixuIconButton(
                icon = Lucide.ChevronLeft,
                contentDescription = "返回",
                onClick = onBack
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = if (useJetpackNativePdf) "系统原生 PDF 预览" else "原生 PDF 预览 · ${appSettings.pdfPagingMode.label}",
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center
                )
            }
            ZhixuIconButton(
                icon = Lucide.SlidersHorizontal,
                contentDescription = "阅读设置",
                onClick = { showSettingsSheet = true }
            )
        }

        ZhixuHairline()

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZhixuColors.CanvasBg)
                .clipToBounds()
        ) {
            val widthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(360)

            if (useJetpackNativePdf) {
                JetpackNativePdfView(
                    pdfPath = pdfFilePath,
                    currentPage = currentPage,
                    programmaticPageNonce = programmaticNonce,
                    requestedZoom = requestedZoom,
                    zoomRequestNonce = zoomRequestNonce,
                    onPageCountLoaded = { jetpackPageCount = it },
                    onVisiblePageChanged = { if (currentPage != it) currentPage = it },
                    onUnsupportedOrError = { jetpackPdfFailed = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                when (appSettings.pdfPagingMode) {
                PdfPagingMode.HORIZONTAL -> {
                    val pagerState = rememberPagerState(
                        initialPage = (currentPage - 1).coerceIn(0, totalPages - 1),
                        pageCount = { totalPages }
                    )
                    val pageZoomFractions = remember(pdfFilePath) { mutableStateMapOf<Int, Float>() }
                    val isCurrentZoomed = (pageZoomFractions[pagerState.currentPage] ?: 0f) > 0.04f

                    LaunchedEffect(pagerState) {
                        snapshotFlow { pagerState.settledPage }
                            .distinctUntilChanged()
                            .collect { settled ->
                                val next = settled + 1
                                if (currentPage != next) currentPage = next
                            }
                    }

                    LaunchedEffect(programmaticNonce) {
                        if (programmaticNonce > 0) {
                            val targetIdx = (currentPage - 1).coerceIn(0, totalPages - 1)
                            if (pagerState.currentPage != targetIdx) {
                                pagerState.animateScrollToPage(targetIdx)
                            }
                        }
                    }

                    HorizontalPager(
                        state = pagerState,
                        beyondViewportPageCount = 1,
                        pageSpacing = 10.dp,
                        userScrollEnabled = !isCurrentZoomed,
                        modifier = Modifier.fillMaxSize()
                    ) { pageIdx ->
                        val pageZoom = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 3.5f))
                        val scrollState = rememberScrollState()
                        val isPageZoomed = (pageZoom.zoomFraction ?: 0f) > 0.08f
                        val renderWidth = appSettings.pdfRenderQuality.computeRenderWidth(widthPx, isPageZoomed)

                        LaunchedEffect(pageZoom.zoomFraction) {
                            pageZoomFractions[pageIdx] = pageZoom.zoomFraction ?: 0f
                        }

                        LaunchedEffect(pagerState.currentPage, pageZoom) {
                            if (pagerState.currentPage == pageIdx) {
                                activeZoomState = pageZoom
                            } else {
                                scrollState.scrollTo(0)
                                runCatching { pageZoom.resetZoom(snap()) }
                                pageZoomFractions[pageIdx] = 0f
                            }
                        }

                        val bitmap by produceState<Bitmap?>(initialValue = null, pdfDoc, pageIdx, renderWidth) {
                            value = if (pdfDoc != null && pageIdx in 0 until pdfDoc.pageCount) {
                                runCatching { pdfDoc.renderPage(pageIdx, renderWidth) }.getOrNull()
                            } else null
                        }
                        val aspect = pageAspects[pageIdx] ?: 1.6f
                        LaunchedEffect(pdfDoc, pageIdx) {
                            if (pdfDoc != null && !pageAspects.containsKey(pageIdx)) {
                                pageAspects[pageIdx] = pdfDoc.getPageAspectRatio(pageIdx)
                            }
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .zoomable(state = pageZoom)
                                .verticalScroll(scrollState)
                                .padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PreviewPdfSheet(
                                bitmap = bitmap,
                                aspectRatio = aspect,
                                pageNumber = pageIdx + 1
                            )
                        }
                    }
                }

                PdfPagingMode.VERTICAL_CONTINUOUS -> {
                    val lazyListState = rememberLazyListState(
                        initialFirstVisibleItemIndex = (currentPage - 1).coerceIn(0, totalPages - 1)
                    )
                    val continuousZoom = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 3.5f))
                    LaunchedEffect(continuousZoom) {
                        activeZoomState = continuousZoom
                    }
                    val isZoomed = (continuousZoom.zoomFraction ?: 0f) > 0.08f
                    val renderWidth = appSettings.pdfRenderQuality.computeRenderWidth(widthPx, isZoomed)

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
                                if (currentPage != visiblePage) currentPage = visiblePage
                            }
                    }

                    LaunchedEffect(programmaticNonce) {
                        if (programmaticNonce > 0) {
                            lazyListState.animateScrollToItem((currentPage - 1).coerceIn(0, totalPages - 1))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .zoomable(state = continuousZoom)
                    ) {
                        LazyColumn(
                            state = lazyListState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(10.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(totalPages, key = { it }) { pageIdx ->
                                val bitmap by produceState<Bitmap?>(initialValue = null, pdfDoc, pageIdx, renderWidth) {
                                    value = if (pdfDoc != null && pageIdx in 0 until pdfDoc.pageCount) {
                                        runCatching { pdfDoc.renderPage(pageIdx, renderWidth) }.getOrNull()
                                    } else null
                                }
                                val aspect = pageAspects[pageIdx] ?: 1.6f
                                LaunchedEffect(pdfDoc, pageIdx) {
                                    if (pdfDoc != null && !pageAspects.containsKey(pageIdx)) {
                                        pageAspects[pageIdx] = pdfDoc.getPageAspectRatio(pageIdx)
                                    }
                                }
                                PreviewPdfSheet(
                                    bitmap = bitmap,
                                    aspectRatio = aspect,
                                    pageNumber = pageIdx + 1
                                )
                            }
                        }
                    }
                }
            }
            }
        }

        ZhixuReadingProgressBar(
            progress = (currentPage.toFloat() / totalPages.coerceAtLeast(1)).coerceIn(0f, 1f),
            height = 2.5.dp,
            modifier = Modifier.fillMaxWidth()
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZhixuColors.PanelBg)
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            ZhixuLightButton(
                onClick = {
                    if (currentPage > 1) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentPage--
                        programmaticNonce++
                    }
                },
                enabled = currentPage > 1,
                chromeHeight = 38.dp,
                contentPadding = PaddingValues(horizontal = 11.dp)
            ) {
                Icon(Lucide.ChevronLeft, contentDescription = null, modifier = Modifier.size(15.dp))
                Text("上一页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            if (totalPages > 1) {
                ZhixuLightButton(
                    onClick = { showPageJumpSheet = true },
                    softBackground = true,
                    chromeHeight = 36.dp,
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text(
                        text = "第 $currentPage / $totalPages 页",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary
                    )
                }
            } else {
                Text(
                    text = "第 $currentPage / $totalPages 页",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary
                )
            }

            ZhixuLightButton(
                onClick = {
                    if (currentPage < totalPages) {
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        currentPage++
                        programmaticNonce++
                    }
                },
                enabled = currentPage < totalPages,
                chromeHeight = 38.dp,
                contentPadding = PaddingValues(horizontal = 11.dp)
            ) {
                Text("下一页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(15.dp))
            }
        }
    }

    if (showPageJumpSheet && totalPages > 1) {
        val jumpSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        var scrubPage by remember(currentPage) { mutableFloatStateOf(currentPage.toFloat()) }
        val scrubInt = scrubPage.roundToInt().coerceIn(1, totalPages)
        ModalBottomSheet(
            onDismissRequest = { showPageJumpSheet = false },
            sheetState = jumpSheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("快速跳页", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "第 $scrubInt / $totalPages 页（${((scrubInt * 100f) / totalPages).roundToInt()}%）",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZhixuColors.CinnabarRed
                    )
                }
                Slider(
                    value = scrubPage,
                    onValueChange = { next ->
                        val prevInt = scrubPage.roundToInt()
                        scrubPage = next
                        if (next.roundToInt() != prevInt) {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        }
                    },
                    valueRange = 1f..totalPages.toFloat(),
                    onValueChangeFinished = {
                        val target = scrubPage.roundToInt().coerceIn(1, totalPages)
                        currentPage = target
                        programmaticNonce++
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = ZhixuColors.CinnabarRed,
                        activeTrackColor = ZhixuColors.CinnabarRed,
                        inactiveTrackColor = ZhixuColors.PanelBg
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }

    if (showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("阅读设置", style = MaterialTheme.typography.titleMedium)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ZhixuColors.PanelBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text("PDF 缩放（支持双指自由缩放）", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ZhixuLightButton(
                                onClick = {
                                    if (useJetpackNativePdf) {
                                        requestedZoom = 1.0f
                                        zoomRequestNonce++
                                    } else {
                                        scope.launch { runCatching { activeZoomState?.resetZoom() } }
                                    }
                                    showSettingsSheet = false
                                }
                            ) { Text("适应屏幕", fontSize = 12.sp) }
                            ZhixuLightButton(
                                onClick = {
                                    if (useJetpackNativePdf) {
                                        requestedZoom = 1.5f
                                        zoomRequestNonce++
                                    } else {
                                        scope.launch { runCatching { activeZoomState?.zoomTo(1.5f) } }
                                    }
                                    showSettingsSheet = false
                                }
                            ) { Text("1.5x 放大", fontSize = 12.sp) }
                            ZhixuLightButton(
                                onClick = {
                                    if (useJetpackNativePdf) {
                                        requestedZoom = 2.0f
                                        zoomRequestNonce++
                                    } else {
                                        scope.launch { runCatching { activeZoomState?.zoomTo(2.0f) } }
                                    }
                                    showSettingsSheet = false
                                }
                            ) { Text("2.0x 特写", fontSize = 12.sp) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewPdfSheet(
    bitmap: Bitmap?,
    aspectRatio: Float,
    pageNumber: Int
) {
    if (bitmap == null) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = ZhixuColors.SheetWhite,
            border = BorderStroke(1.dp, ZhixuColors.Hairline),
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(aspectRatio.coerceIn(0.45f, 2.0f))
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
            }
        }
    } else {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Color.White,
            border = BorderStroke(1.dp, ZhixuColors.Hairline),
            modifier = Modifier.fillMaxWidth()
        ) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = "预览第 $pageNumber 页",
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}
