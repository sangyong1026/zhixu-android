package site.sangyong.zhixu.ui.speaker

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.view.HapticFeedbackConstants
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.RotateCcw
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.WifiOff
import com.composables.icons.lucide.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuFormatBadge
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuLivePulseDot
import site.sangyong.zhixu.core.ui.ZhixuReadingProgressBar
import site.sangyong.zhixu.data.pdf.NativePdfDocument
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.ui.paper.JetpackNativePdfView
import site.sangyong.zhixu.ui.paper.JetpackPdfSupport
import java.io.ByteArrayInputStream
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeakerScreen(
    viewModel: SpeakerViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsState()
    val builtinFontSp by viewModel.builtinFontSp.collectAsState()
    val appSettings by viewModel.appSettings.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    DisposableEffect(view, appSettings.keepScreenOn) {
        val prev = view.keepScreenOn
        view.keepScreenOn = appSettings.keepScreenOn
        onDispose { view.keepScreenOn = prev }
    }

    var auxExpanded by remember { mutableStateOf(true) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var htmlScrollTopNonce by remember { mutableIntStateOf(0) }
    var requestedPdfZoom by remember(state.localPdfPath) { mutableStateOf<Float?>(null) }
    var pdfZoomRequestNonce by remember(state.localPdfPath) { mutableIntStateOf(0) }

    val scrollState = rememberScrollState()
    val zoomableState = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 3.0f))

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.startPolling()
                    viewModel.forcePollNow()
                }
                Lifecycle.Event.ON_PAUSE -> viewModel.stopPolling()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Reset scroll & zoom ONLY when scrollResetNonce advances (page/source change; NEVER on same-PDF slide changes!)
    LaunchedEffect(state.scrollResetNonce) {
        if (state.scrollResetNonce > 0 && !state.isPdfMode) {
            scrollState.scrollTo(0)
            runCatching { zoomableState.resetZoom(androidx.compose.animation.core.snap()) }
        }
    }

    // Scroll-driven auxiliary bar collapse, strictly locked when PDF is zoomed in
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 40.dp.toPx() }
    val expandThresholdPx = with(density) { 24.dp.toPx() }
    LaunchedEffect(scrollState, zoomableState, appSettings.speakerAutoCollapse) {
        if (!appSettings.speakerAutoCollapse) {
            auxExpanded = true
            return@LaunchedEffect
        }
        var lastScroll = 0
        var accum = 0f
        snapshotFlow { scrollState.value }.collect { top ->
            val zoomFraction = zoomableState.zoomFraction ?: 0f
            if (zoomFraction > 0.02f) {
                lastScroll = top
                accum = 0f
                return@collect
            }
            val delta = (top - lastScroll).toFloat()
            lastScroll = top
            if (delta == 0f) return@collect
            accum = if (sign(delta) == sign(accum)) accum + delta else delta
            if (!auxExpanded && (top <= 8 || accum <= -expandThresholdPx)) {
                auxExpanded = true
                accum = 0f
            } else if (auxExpanded && accum >= collapseThresholdPx) {
                auxExpanded = false
                accum = 0f
            }
        }
    }

    // Use Jetpack native PdfView on supported devices; fall back to NativePdfDocument when unsupported or on error
    var jetpackPdfFailed by remember(state.localPdfPath) { mutableStateOf(false) }
    val useJetpackNativePdf = JetpackPdfSupport.isSupported() && !jetpackPdfFailed
    val pdfDoc = remember(state.localPdfPath, useJetpackNativePdf) {
        if (!useJetpackNativePdf) {
            state.localPdfPath?.let { path ->
                runCatching { NativePdfDocument(File(path)) }.getOrNull()
            }
        } else {
            null
        }
    }
    DisposableEffect(pdfDoc) {
        onDispose { pdfDoc?.close() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
    ) {
        // 1. Compact Top Bar (52dp, mathematically centered title + icon-only controls)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 4.dp)
        ) {
            ZhixuIconButton(
                icon = Lucide.ChevronLeft,
                contentDescription = "返回",
                onClick = onBack,
                modifier = Modifier.align(Alignment.CenterStart)
            )

            Text(
                text = "演讲讲稿",
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 96.dp)
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.align(Alignment.CenterEnd)
            ) {
                ZhixuIconButton(
                    icon = if (auxExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                    contentDescription = if (auxExpanded) "收起同步与来源栏" else "展开同步与来源栏",
                    tint = ZhixuColors.InkMuted,
                    onClick = { auxExpanded = !auxExpanded }
                )
                ZhixuIconButton(
                    icon = Lucide.SlidersHorizontal,
                    contentDescription = "阅读设置",
                    tint = ZhixuColors.InkPrimary,
                    onClick = { showSettingsSheet = true }
                )
            }
        }

        ZhixuHairline()

        // 2. Collapsible Auxiliary Header (Sync Status Row + Source Picker Row)
        AnimatedVisibility(
            visible = auxExpanded,
            enter = expandVertically(tween(200)) + fadeIn(tween(160)),
            exit = shrinkVertically(tween(200)) + fadeOut(tween(160))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Row A: Sync status & presentation title
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 6.dp)
                    ) {
                        val (statusText, statusColor) = when (state.syncBadgeMode) {
                            SyncBadgeMode.LIVE -> "跟随电脑" to ZhixuColors.LiveGreen
                            SyncBadgeMode.PAUSED -> "同步已暂停" to ZhixuColors.PausedAmber
                            SyncBadgeMode.FREE_BROWSE -> "自由浏览" to ZhixuColors.PausedAmber
                            SyncBadgeMode.INDEPENDENT -> "独立阅读" to ZhixuColors.InkMuted
                            SyncBadgeMode.ENDED -> "演示已结束" to ZhixuColors.InkMuted
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                        ) {
                            if (state.syncBadgeMode == SyncBadgeMode.LIVE) {
                                ZhixuLivePulseDot(color = statusColor, size = 7.dp)
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                            }
                            Text(
                                text = statusText,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = statusColor
                            )
                        }
                        Text(
                            text = state.notes?.title ?: "正在读取讲稿…",
                            fontSize = 12.sp,
                            color = ZhixuColors.InkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (state.selectedSource != null && state.hasAnyMapping && !state.ended) {
                        ZhixuLightButton(
                            onClick = viewModel::toggleIndependentReading,
                            softBackground = !state.independentReading,
                            activeTint = state.independentReading,
                            chromeHeight = 32.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(
                                text = if (state.independentReading) "恢复按页跟随" else "独立阅读",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                ZhixuHairline()

                // Row B: Source Picker Bar (>= 48dp touch height)
                val src = state.selectedSource
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 48.dp)
                        .background(ZhixuColors.PanelBg)
                        .clickable(enabled = !state.ended && state.notes != null) { showSourceSheet = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ZhixuFormatBadge(
                        label = formatShortTag(src?.format),
                        isRedAccent = src?.isPdf == true
                    )
                    Text(
                        text = src?.name ?: "稿件内置讲稿",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZhixuColors.InkPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("切换来源", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                        Icon(Lucide.ChevronDown, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(14.dp))
                    }
                }

                ZhixuHairline()
            }
        }

        // 3. Dismissible Notice Banner (Unmapped / Paused / Ended)
        val notice = state.activeNotice
        AnimatedVisibility(visible = notice != null) {
            if (notice != null) {
                val isAmber = notice is SpeakerNotice.OfflinePaused
                val isQuiet = notice is SpeakerNotice.Ended
                val bg = when {
                    isAmber -> ZhixuColors.PausedAmberWash
                    isQuiet -> ZhixuColors.PanelBg
                    else -> ZhixuColors.RedWash
                }
                val fg = when {
                    isAmber -> ZhixuColors.PausedAmber
                    isQuiet -> ZhixuColors.InkMuted
                    else -> ZhixuColors.CinnabarRed
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isAmber) Lucide.WifiOff else Lucide.CircleAlert,
                            contentDescription = null,
                            tint = fg,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(text = notice.text, fontSize = 12.sp, color = fg, lineHeight = 17.sp)
                    }
                    if (notice.dismissible) {
                        ZhixuIconButton(
                            icon = Lucide.X,
                            contentDescription = "关闭提示",
                            tint = fg,
                            onClick = viewModel::dismissUnmappedNotice
                        )
                    }
                }
                ZhixuHairline()
            }
        }

        // 4. Continuous Reading Viewport + Bottom-Right Floating Return Capsule
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZhixuColors.CanvasBg)
        ) {
            val viewportWidthPx = with(density) { maxWidth.toPx() }.roundToInt().coerceAtLeast(360)

            when {
                state.isLoadingNotes && state.notes == null -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                    }
                }
                state.isUnsupportedFormatMode -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(20.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZhixuColors.SheetWhite,
                            border = BorderStroke(1.dp, ZhixuColors.Hairline)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("首版原生支持内置讲稿与 PDF", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "当前来源「${state.selectedSource?.name.orEmpty()}」为网页/文档格式。请切换为 PDF 或稿件内置讲稿阅读。",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                ZhixuLightButton(onClick = { showSourceSheet = true }, activeTint = true) {
                                    Text("切换讲稿来源", fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                state.isHtmlMode -> {
                    val isDark = ZhixuColors.IsDark
                    val collapseThresholdPxLocal = with(density) { 40.dp.toPx() }
                    val expandThresholdPxLocal = with(density) { 24.dp.toPx() }
                    when {
                        state.htmlLoadError != null && state.localHtmlPath == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(20.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = ZhixuColors.SheetWhite,
                                    border = BorderStroke(1.dp, ZhixuColors.Hairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = state.htmlLoadError ?: "网页/文档讲稿暂时无法读取",
                                            color = ZhixuColors.CinnabarRed,
                                            fontSize = 13.sp
                                        )
                                        ZhixuLightButton(onClick = viewModel::retryLoadSource, activeTint = true) {
                                            Text("重试读取", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        state.localHtmlPath == null -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                            }
                        }
                        else -> {
                            val rawHtml by produceState<String?>(initialValue = null, state.localHtmlPath) {
                                value = withContext(Dispatchers.IO) {
                                    state.localHtmlPath?.let { path ->
                                        runCatching { File(path).readText(Charsets.UTF_8) }.getOrNull()
                                    }.orEmpty()
                                }
                            }
                            val loadedHtml = rawHtml
                            if (loadedHtml == null) {
                                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                                }
                            } else if (loadedHtml.isBlank()) {
                                Box(Modifier.fillMaxSize().padding(20.dp), contentAlignment = Alignment.Center) {
                                    Text("这份讲稿没有可显示的内容。", fontSize = 13.sp, color = ZhixuColors.InkMuted)
                                }
                            } else {
                                SpeakerHtmlReaderView(
                                    rawHtml = loadedHtml,
                                    isDark = isDark,
                                    builtinFontSp = builtinFontSp,
                                    activeAnchor = if (state.isEffectivelyIndependent) null else state.activeHtmlAnchor,
                                    jumpNonce = state.htmlJumpNonce,
                                    scrollTopNonce = htmlScrollTopNonce,
                                    autoCollapse = appSettings.speakerAutoCollapse,
                                    collapseThresholdPx = collapseThresholdPxLocal,
                                    expandThresholdPx = expandThresholdPxLocal,
                                    onAuxExpandedChange = { expanded -> auxExpanded = expanded }
                                )
                            }
                        }
                    }
                }
                state.isPdfMode -> {
                    when {
                        state.pdfLoadError != null && state.localPdfPath == null -> {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = ZhixuColors.SheetWhite,
                                    border = BorderStroke(1.dp, ZhixuColors.Hairline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally
                                    ) {
                                        Text(
                                            text = state.pdfLoadError ?: "PDF 暂时无法读取",
                                            color = ZhixuColors.CinnabarRed,
                                            fontSize = 13.sp
                                        )
                                        ZhixuLightButton(onClick = viewModel::retryLoadSource, activeTint = true) {
                                            Text("重试读取", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                        state.localPdfPath == null || (!useJetpackNativePdf && pdfDoc == null) -> {
                            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator(color = ZhixuColors.CinnabarRed, modifier = Modifier.size(28.dp))
                            }
                        }
                        useJetpackNativePdf -> {
                            val localPath = state.localPdfPath!!
                            JetpackNativePdfView(
                                pdfPath = localPath,
                                currentPage = state.documentPage,
                                programmaticPageNonce = state.scrollResetNonce,
                                effectiveFilter = PdfColorFilterMode.ORIGINAL,
                                requestedZoom = requestedPdfZoom,
                                zoomRequestNonce = pdfZoomRequestNonce,
                                onVisiblePageChangedWithTotal = { visiblePage, totalPages ->
                                    viewModel.onPdfPageScrolled(visiblePage, totalPages)
                                },
                                onUnsupportedOrError = { jetpackPdfFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                        else -> {
                            val nonNullPdfDoc = pdfDoc!!
                            key(state.localPdfPath, nonNullPdfDoc) {
                                val totalPdfPages = nonNullPdfDoc.pageCount.coerceAtLeast(1)
                                val pdfListState = rememberLazyListState(
                                    initialFirstVisibleItemIndex = (state.documentPage - 1).coerceIn(0, totalPdfPages - 1)
                                )
                                val pageAspects = remember(nonNullPdfDoc) { mutableStateMapOf<Int, Float>() }
                                val isZoomed = (zoomableState.zoomFraction ?: 0f) > 0.04f
                                val isHighResZoom = (zoomableState.zoomFraction ?: 0f) > 0.08f
                                val renderWidth = appSettings.pdfRenderQuality.computeRenderWidth(viewportWidthPx, isHighResZoom)
                                var isProgrammaticJump by remember(nonNullPdfDoc) { mutableStateOf(false) }
                                var userHasScrolled by remember(nonNullPdfDoc) { mutableStateOf(false) }

                                LaunchedEffect(state.scrollResetNonce) {
                                    if (state.scrollResetNonce > 0) {
                                        isProgrammaticJump = true
                                        userHasScrolled = false
                                        try {
                                            runCatching { zoomableState.resetZoom(androidx.compose.animation.core.snap()) }
                                            pdfListState.scrollToItem((state.documentPage - 1).coerceIn(0, totalPdfPages - 1))
                                        } finally {
                                            isProgrammaticJump = false
                                        }
                                    }
                                }

                                LaunchedEffect(pdfListState) {
                                    snapshotFlow { pdfListState.isScrollInProgress }
                                        .collect { inProgress ->
                                            if (inProgress && !isProgrammaticJump) {
                                                userHasScrolled = true
                                            }
                                        }
                                }

                                LaunchedEffect(pdfListState, totalPdfPages) {
                                    snapshotFlow {
                                        val info = pdfListState.layoutInfo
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
                                            if (userHasScrolled && !isProgrammaticJump) {
                                                viewModel.onPdfPageScrolled(visiblePage, totalPdfPages)
                                            }
                                        }
                                }

                                val pdfAutoCollapseConnection = remember(
                                    pdfListState,
                                    zoomableState,
                                    appSettings.speakerAutoCollapse,
                                    collapseThresholdPx,
                                    expandThresholdPx
                                ) {
                                    var accum = 0f
                                    object : NestedScrollConnection {
                                        override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                                            if (!appSettings.speakerAutoCollapse || (zoomableState.zoomFraction ?: 0f) > 0.02f) {
                                                accum = 0f
                                                return Offset.Zero
                                            }
                                            val dy = -available.y
                                            if (dy == 0f) return Offset.Zero
                                            accum = if (sign(dy) == sign(accum)) accum + dy else dy
                                            val atVeryTop = pdfListState.firstVisibleItemIndex == 0 &&
                                                pdfListState.firstVisibleItemScrollOffset <= 8
                                            if (!auxExpanded && (atVeryTop || accum <= -expandThresholdPx)) {
                                                auxExpanded = true
                                                accum = 0f
                                            } else if (auxExpanded && accum >= collapseThresholdPx) {
                                                auxExpanded = false
                                                accum = 0f
                                            }
                                            return Offset.Zero
                                        }
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .zoomable(state = zoomableState)
                                ) {
                                    LazyColumn(
                                        state = pdfListState,
                                        userScrollEnabled = !isZoomed,
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .nestedScroll(pdfAutoCollapseConnection),
                                        contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 84.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        items(totalPdfPages, key = { it }) { pageIdx ->
                                            val pageNumber = pageIdx + 1
                                            val aspect = pageAspects[pageIdx] ?: 0.72f
                                            LaunchedEffect(nonNullPdfDoc, pageIdx) {
                                                if (!pageAspects.containsKey(pageIdx)) {
                                                    pageAspects[pageIdx] = nonNullPdfDoc.getPageAspectRatio(pageIdx)
                                                }
                                            }
                                            val pageBitmap by produceState<Bitmap?>(
                                                initialValue = null,
                                                nonNullPdfDoc,
                                                pageIdx,
                                                renderWidth
                                            ) {
                                                value = if (pageIdx in 0 until nonNullPdfDoc.pageCount) {
                                                    runCatching { nonNullPdfDoc.renderPage(pageIdx, renderWidth) }.getOrNull()
                                                } else null
                                            }

                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = Color.White,
                                                border = BorderStroke(1.dp, ZhixuColors.Hairline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                if (pageBitmap == null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(aspect.coerceIn(0.45f, 1.8f)),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        CircularProgressIndicator(
                                                            color = ZhixuColors.CinnabarRed,
                                                            modifier = Modifier.size(26.dp)
                                                        )
                                                    }
                                                } else {
                                                    Image(
                                                        bitmap = pageBitmap!!.asImageBitmap(),
                                                        contentDescription = "PDF 第 $pageNumber 页",
                                                        contentScale = ContentScale.FillWidth,
                                                        modifier = Modifier.fillMaxWidth()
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
                else -> {
                    // Built-in Speaker Notes (18-20sp clean paper typography)
                    val slide = state.currentSlide
                    val next = state.nextSlide
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(scrollState)
                            .padding(start = 10.dp, end = 10.dp, top = 10.dp, bottom = 84.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZhixuColors.SheetWhite,
                            border = BorderStroke(1.dp, ZhixuColors.Hairline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = slide?.title?.takeIf { it.isNotBlank() } ?: "第 ${state.localSlideIndex + 1} 页",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZhixuColors.InkPrimary,
                                    lineHeight = 24.sp
                                )
                                Text(
                                    text = slide?.notes?.takeIf { it.isNotBlank() } ?: "这一页暂无讲稿。",
                                    fontSize = builtinFontSp.sp,
                                    lineHeight = (builtinFontSp * 1.65f).sp,
                                    color = ZhixuColors.InkPrimary
                                )
                                if (next != null) {
                                    ZhixuHairline(modifier = Modifier.padding(top = 6.dp))
                                    Text("下一页", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                                    Text(
                                        text = next.title.ifBlank { "第 ${state.localSlideIndex + 2} 页" },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ZhixuColors.InkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom-Right Floating Red Capsule FAB (always accessible even when top auxiliary bar is collapsed!)
            if (state.showReturnFab) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(end = 12.dp, bottom = 12.dp)
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(CircleShape)
                        .clickable {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.resumeFollowingDesktop()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.CinnabarRed,
                        shadowElevation = 5.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Lucide.RotateCcw, contentDescription = null, tint = Color.White, modifier = Modifier.size(15.dp))
                            Text(
                                text = "回到电脑第 ${state.desktopSlideIndex + 1} 页",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // 5. Disciplined Bottom Bar: ONLY Prev / Dual Page Counter / Next (hidden in independent HTML mode)
        val hideBottomBarForIndependentHtml = state.isHtmlMode && state.isEffectivelyIndependent
        if (!hideBottomBarForIndependentHtml) {
        val isIndependentPdf = state.isPdfMode && state.isEffectivelyIndependent
        val currentIdx = if (isIndependentPdf) state.documentPage - 1 else state.localSlideIndex
        val totalCnt = if (isIndependentPdf) (state.selectedSource?.pages ?: 1) else state.totalSlides

        ZhixuReadingProgressBar(
            progress = ((currentIdx + 1).toFloat() / totalCnt.coerceAtLeast(1)).coerceIn(0f, 1f),
            height = 2.dp,
            modifier = Modifier.fillMaxWidth()
        )

        var pulseTarget by remember { mutableStateOf(false) }
        LaunchedEffect(state.counterPulseNonce) {
            if (state.counterPulseNonce > 0) {
                pulseTarget = true
                kotlinx.coroutines.delay(550)
                pulseTarget = false
            }
        }
        val counterBg by animateColorAsState(
            targetValue = if (pulseTarget) ZhixuColors.LiveGreenWash else Color.Transparent,
            animationSpec = tween(300),
            label = "counterPulse"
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
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    viewModel.movePage(-1)
                },
                enabled = currentIdx > 0,
                chromeHeight = 38.dp,
                contentPadding = PaddingValues(horizontal = 11.dp)
            ) {
                Icon(Lucide.ChevronLeft, contentDescription = null, modifier = Modifier.size(15.dp))
                Text("上一页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .background(counterBg, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 3.dp)
            ) {
                val primaryText = if (isIndependentPdf) {
                    "PDF ${state.documentPage} / ${state.selectedSource?.pages ?: 1}"
                } else {
                    "演示 ${state.localSlideIndex + 1} / ${state.totalSlides.coerceAtLeast(1)}"
                }
                Text(
                    text = primaryText,
                    fontSize = 15.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary
                )
                if (state.isPdfMode && !isIndependentPdf) {
                    Text(
                        text = "PDF ${state.documentPage} / ${state.selectedSource?.pages ?: 1}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZhixuColors.InkMuted
                    )
                }
            }

            ZhixuLightButton(
                onClick = {
                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                    viewModel.movePage(+1)
                },
                enabled = currentIdx < totalCnt - 1,
                chromeHeight = 38.dp,
                contentPadding = PaddingValues(horizontal = 11.dp)
            ) {
                Text("下一页", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Icon(Lucide.ChevronRight, contentDescription = null, modifier = Modifier.size(15.dp))
            }
        }
        }
    }

    // Source Picker Bottom Sheet
    if (showSourceSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSourceSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("选择讲稿来源", style = MaterialTheme.typography.titleMedium)
                Text("点选即返回阅读 · 支持长文件名自动换行", style = MaterialTheme.typography.bodySmall)

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    // Built-in Notes option
                    item {
                        val isCurrent = state.selectedSourceId.isEmpty()
                        SourceChoiceRow(
                            tag = "内置",
                            isPdf = false,
                            title = "稿件内置讲稿",
                            subtitle = "${state.totalSlides} 页逐页提纲 · 可跟随电脑",
                            isCurrent = isCurrent,
                            enabled = true,
                            onClick = {
                                viewModel.selectSource("")
                                showSourceSheet = false
                            }
                        )
                    }

                    // Attached sources (PDF + HTML / Word / Markdown / TXT enabled)
                    items(state.notes?.sources.orEmpty(), key = { it.id }) { src ->
                        val isCurrent = src.id == state.selectedSourceId
                        val supported = src.isSupportedFormat
                        val sub = if (supported) {
                            listOfNotNull(
                                src.pages?.let { "$it 页" },
                                if (src.hasAnyMapping) "可跟随电脑" else "独立阅读"
                            ).joinToString(" · ")
                        } else {
                            "暂不支持此格式，请在电脑端切换为其他讲稿"
                        }
                        SourceChoiceRow(
                            tag = formatShortTag(src.format),
                            isPdf = src.isPdf,
                            title = src.name,
                            subtitle = sub,
                            isCurrent = isCurrent,
                            enabled = supported,
                            onClick = {
                                viewModel.selectSource(src.id)
                                showSourceSheet = false
                            }
                        )
                    }
                }
            }
        }
    }

    // Reading Settings Bottom Sheet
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

                if (state.isPdfMode) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZhixuColors.PanelBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text("PDF 缩放（支持双指自由缩放，缩放时不收栏）", style = MaterialTheme.typography.titleSmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ZhixuLightButton(
                                    onClick = {
                                        if (useJetpackNativePdf) {
                                            requestedPdfZoom = 1.0f
                                            pdfZoomRequestNonce++
                                        } else {
                                            scope.launch { runCatching { zoomableState.resetZoom() } }
                                        }
                                        showSettingsSheet = false
                                    }
                                ) { Text("适应屏幕", fontSize = 12.sp) }
                                ZhixuLightButton(
                                    onClick = {
                                        if (useJetpackNativePdf) {
                                            requestedPdfZoom = 1.5f
                                            pdfZoomRequestNonce++
                                        } else {
                                            scope.launch { runCatching { zoomableState.zoomTo(1.5f) } }
                                        }
                                        showSettingsSheet = false
                                    }
                                ) { Text("1.5x 放大", fontSize = 12.sp) }
                                ZhixuLightButton(
                                    onClick = {
                                        if (useJetpackNativePdf) {
                                            requestedPdfZoom = 2.0f
                                            pdfZoomRequestNonce++
                                        } else {
                                            scope.launch { runCatching { zoomableState.zoomTo(2.0f) } }
                                        }
                                        showSettingsSheet = false
                                    }
                                ) { Text("2.0x 特写", fontSize = 12.sp) }
                            }
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZhixuColors.PanelBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (state.isHtmlMode) "文档讲稿正文字号" else "内置讲稿正文字号",
                                    style = MaterialTheme.typography.titleSmall
                                )
                                Text("${builtinFontSp.roundToInt()}sp", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ZhixuLightButton(onClick = { viewModel.adjustBuiltinFont(-1f) }) {
                                    Text("A− 缩小", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                ZhixuLightButton(onClick = { viewModel.adjustBuiltinFont(+1f) }) {
                                    Text("A+ 放大", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (state.isHtmlMode) {
                                    ZhixuLightButton(
                                        onClick = {
                                            htmlScrollTopNonce++
                                            showSettingsSheet = false
                                        }
                                    ) {
                                        Text("回到顶部", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SpeakerHtmlReaderView(
    rawHtml: String,
    isDark: Boolean,
    builtinFontSp: Float,
    activeAnchor: String?,
    jumpNonce: Int,
    scrollTopNonce: Int,
    autoCollapse: Boolean,
    collapseThresholdPx: Float,
    expandThresholdPx: Float,
    onAuxExpandedChange: (Boolean) -> Unit
) {
    val preparedHtml by produceState(initialValue = "", rawHtml, isDark) {
        value = withContext(Dispatchers.Default) {
            SpeakerHtmlSanitizer.prepareDocumentHtml(rawHtml, isDark)
        }
    }
    val textZoomPct = remember(builtinFontSp) {
        ((builtinFontSp / 18f) * 100f).roundToInt().coerceIn(75, 165)
    }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var loadedKey by remember { mutableStateOf("") }
    var pageReady by remember(preparedHtml) { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    LaunchedEffect(webViewRef, pageReady, activeAnchor, jumpNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        val anchor = activeAnchor?.takeIf { it.isNotBlank() } ?: return@LaunchedEffect
        if (!pageReady) return@LaunchedEffect
        wv.evaluateJavascript(SpeakerHtmlSanitizer.buildAnchorScrollJs(anchor), null)
    }

    LaunchedEffect(webViewRef, pageReady, scrollTopNonce) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (!pageReady || scrollTopNonce <= 0) return@LaunchedEffect
        wv.evaluateJavascript(SpeakerHtmlSanitizer.buildScrollTopJs(), null)
    }

    LaunchedEffect(webViewRef, textZoomPct) {
        val wv = webViewRef ?: return@LaunchedEffect
        if (wv.settings.textZoom != textZoomPct) {
            wv.settings.textZoom = textZoomPct
        }
    }

    val bgHex = if (isDark) "#1E1C1A" else "#FAF8F4"

    Box(modifier = Modifier.fillMaxSize().background(if (isDark) Color(0xFF1E1C1A) else Color(0xFFFAF8F4))) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                WebView(ctx).apply {
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                    setBackgroundColor(AndroidColor.parseColor(bgHex))
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = false
                    settings.blockNetworkLoads = true
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.loadWithOverviewMode = true
                    settings.useWideViewPort = true
                    settings.builtInZoomControls = true
                    settings.displayZoomControls = false
                    settings.textZoom = textZoomPct
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView?, url: String?) {
                            pageReady = true
                        }

                        override fun shouldInterceptRequest(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): WebResourceResponse? {
                            val reqUrl = request?.url?.toString().orEmpty()
                            if (reqUrl.startsWith("https://zhixu.local/")) {
                                return null
                            }
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }

                        override fun shouldOverrideUrlLoading(
                            view: WebView?,
                            request: WebResourceRequest?
                        ): Boolean {
                            val nextUrl = request?.url?.toString().orEmpty()
                            return !nextUrl.startsWith("https://zhixu.local/")
                        }
                    }
                    var scrollAccum = 0f
                    setOnScrollChangeListener { _, _, scrollY, _, oldScrollY ->
                        if (!autoCollapse) return@setOnScrollChangeListener
                        val top = scrollY.coerceAtLeast(0)
                        val delta = (top - oldScrollY.coerceAtLeast(0)).toFloat()
                        if (delta == 0f) return@setOnScrollChangeListener
                        scrollAccum = if (sign(delta) == sign(scrollAccum)) scrollAccum + delta else delta
                        if (top <= 8 || scrollAccum <= -expandThresholdPx) {
                            onAuxExpandedChange(true)
                            scrollAccum = 0f
                        } else if (scrollAccum >= collapseThresholdPx) {
                            onAuxExpandedChange(false)
                            scrollAccum = 0f
                        }
                    }
                    webViewRef = this
                }
            },
            update = { webView ->
                webView.setBackgroundColor(AndroidColor.parseColor(bgHex))
                if (webView.settings.textZoom != textZoomPct) {
                    webView.settings.textZoom = textZoomPct
                }
                val docKey = "${preparedHtml.hashCode()}_$isDark"
                if (preparedHtml.isNotEmpty() && loadedKey != docKey) {
                    loadedKey = docKey
                    pageReady = false
                    webView.loadDataWithBaseURL(
                        "https://zhixu.local/speaker/",
                        preparedHtml,
                        "text/html",
                        "UTF-8",
                        null
                    )
                }
            }
        )

        if (!pageReady) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = ZhixuColors.CinnabarRed, modifier = Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun SourceChoiceRow(
    tag: String,
    isPdf: Boolean,
    title: String,
    subtitle: String,
    isCurrent: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bg = when {
        !enabled -> ZhixuColors.PaperBg
        isCurrent -> ZhixuColors.RedWash
        else -> ZhixuColors.PanelBg
    }
    val border = if (isCurrent) ZhixuColors.RedWashBorder else ZhixuColors.Hairline

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = bg,
        border = BorderStroke(1.dp, border),
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 52.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ZhixuFormatBadge(
                label = tag,
                isRedAccent = isPdf && enabled,
                modifier = Modifier.padding(top = 2.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = title,
                    fontSize = 13.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (enabled) ZhixuColors.InkPrimary else ZhixuColors.InkSubtle,
                    lineHeight = 19.sp
                )
                Text(
                    text = subtitle,
                    fontSize = 11.5.sp,
                    color = if (enabled) ZhixuColors.InkMuted else ZhixuColors.InkSubtle,
                    lineHeight = 16.sp
                )
            }
            if (isCurrent) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(Lucide.Check, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(15.dp))
                    Text("当前", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = ZhixuColors.CinnabarRed)
                }
            }
        }
    }
}

private fun formatShortTag(format: String?): String = when (format?.lowercase()) {
    "pdf" -> "PDF"
    "html" -> "HTML"
    "docx" -> "Word"
    "markdown" -> "MD"
    "text" -> "TXT"
    else -> "内置"
}
