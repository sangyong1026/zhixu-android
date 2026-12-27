package site.sangyong.zhixu.ui.presentations

import android.content.Intent
import android.view.HapticFeedbackConstants
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.EllipsisVertical
import com.composables.icons.lucide.Eye
import com.composables.icons.lucide.EyeOff
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuFormatBadge
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuLivePulseDot
import site.sangyong.zhixu.core.ui.ZhixuPresentationsSkeleton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.prefs.DeckPreviewMode
import site.sangyong.zhixu.ui.common.ZhixuTopScrimFeatherHeight
import site.sangyong.zhixu.ui.common.ZhixuTopScrimHeader
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PresentationsScreen(
    viewModel: PresentationsViewModel,
    baseUrl: String,
    previewMode: DeckPreviewMode = DeckPreviewMode.INSTANT_WEB,
    scrollToTopNonce: Int = 0,
    bottomContentPadding: Dp = 0.dp,
    onExpandBottomBar: () -> Unit = {},
    onOpenSpeaker: (sid: String) -> Unit,
    onOpenInstantPreview: (title: String, url: String, kind: String, targetId: String, pdfExportable: Boolean) -> Unit,
    onOpenNativePdfPreview: (title: String, localPdf: File) -> Unit,
    onOpenLocalHtmlPreview: (title: String, localHtml: File) -> Unit = { _, _ -> }
) {
    val state by viewModel.uiState.collectAsState()
    val builtinFontSp by viewModel.builtinFontSp.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    val searchFocusRequester = remember { FocusRequester() }
    var kindFilter by remember { mutableStateOf("all") } // "all" | "published" | "draft"
    var showSearchBar by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    val hasDrafts = remember(state.items) { state.items.any { it.kind == "draft" } }
    val hasPublished = remember(state.items) { state.items.any { it.kind == "published" } }
    val filteredItems = remember(state.items, kindFilter, hasDrafts, hasPublished, searchQuery) {
        val byKind = if (!(hasDrafts && hasPublished) || kindFilter == "all") {
            state.items
        } else {
            state.items.filter { it.kind == kindFilter }
        }
        val q = searchQuery.trim().lowercase()
        if (q.isEmpty()) byKind else byKind.filter {
            it.title.lowercase().contains(q) ||
                it.topic.lowercase().contains(q) ||
                it.statusLabel.lowercase().contains(q)
        }
    }

    LaunchedEffect(showSearchBar) {
        if (showSearchBar) {
            runCatching { searchFocusRequester.requestFocus() }
        } else {
            searchQuery = ""
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 12
        }.collect { atTop ->
            if (atTop) onExpandBottomBar()
        }
    }
    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3200L)
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce > 0) {
            listState.animateScrollToItem(0)
        }
    }
    var popupItem by remember { mutableStateOf<PresentationCardItem?>(null) }
    var confirmDeleteDraft by remember { mutableStateOf<PresentationCardItem?>(null) }
    var confirmPublishedAction by remember { mutableStateOf<PresentationCardItem?>(null) }
    var pendingAttachmentDraft by remember { mutableStateOf<PresentationCardItem?>(null) }

    val importPresentationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPresentationFromUri(context, uri)
        }
    }

    val attachDraftFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        val draft = pendingAttachmentDraft
        pendingAttachmentDraft = null
        if (uri != null && draft != null) {
            viewModel.uploadDraftAttachmentFromUri(context, draft, uri)
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshIfStale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val density = LocalDensity.current
    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val contentTopPadding = if (headerHeightPx > 0) {
        (with(density) { headerHeightPx.toDp() } - ZhixuTopScrimFeatherHeight).coerceAtLeast(statusBarTop)
    } else {
        statusBarTop + 68.dp
    }
    val pullRefreshState = rememberPullToRefreshState()

    val headerContent: @Composable () -> Unit = {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Text("演示文稿", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = if (previewMode == DeckPreviewMode.INSTANT_WEB) "实时交互预览 · 支持导入 PDF / PPT / PPTX" else "原生 PDF 预览 · 伴随讲稿",
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (state.items.size >= 3) {
                    ZhixuIconButton(
                        icon = if (showSearchBar) Lucide.X else Lucide.Search,
                        contentDescription = if (showSearchBar) "关闭搜索" else "搜索演示文稿",
                        tint = if (showSearchBar) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            showSearchBar = !showSearchBar
                        }
                    )
                }
                if (state.canImportPresentation) {
                    ZhixuPrimaryButton(
                        onClick = {
                            importPresentationLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.ms-powerpoint",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation"
                                )
                            )
                        },
                        enabled = !state.isImporting && !state.isMutating,
                        chromeHeight = 34.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("导入演示", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }

        androidx.compose.animation.AnimatedVisibility(
            visible = showSearchBar,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            val searchShape = RoundedCornerShape(14.dp)
            Surface(
                shape = searchShape,
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 6.dp)
                    .height(40.dp)
                    .shadow(1.5.dp, searchShape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Lucide.Search, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                    Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                        if (searchQuery.isEmpty()) {
                            Text("搜索标题、主题或状态…", fontSize = 13.sp, color = ZhixuColors.InkSubtle)
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.sp,
                                color = ZhixuColors.InkPrimary
                            ),
                            cursorBrush = SolidColor(ZhixuColors.CinnabarRed),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(searchFocusRequester)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { searchQuery = "" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Lucide.X, contentDescription = "清除搜索", tint = ZhixuColors.InkMuted, modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }
        }

        if (hasDrafts && hasPublished) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("all" to "全部", "published" to "已发布", "draft" to "草稿").forEach { (key, label) ->
                    val selected = kindFilter == key
                    Surface(
                        shape = CircleShape,
                        color = if (selected) ZhixuColors.InkPrimary else ZhixuColors.SheetWhite,
                        border = BorderStroke(0.6.dp, if (selected) ZhixuColors.InkPrimary else ZhixuColors.Hairline),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                kindFilter = key
                            }
                    ) {
                        Text(
                            text = label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) ZhixuColors.PaperBg else ZhixuColors.InkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(initial = false) },
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = contentTopPadding),
                    containerColor = ZhixuColors.SheetWhite,
                    color = ZhixuColors.CinnabarRed
                )
            },
            modifier = Modifier.fillMaxSize()
        ) {
            if (state.isLoading) {
                ZhixuPresentationsSkeleton(modifier = Modifier.fillMaxSize().padding(top = contentTopPadding))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = contentTopPadding + 10.dp, end = 16.dp, bottom = 16.dp + bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    state.importState?.let { importSt ->
                        item(key = "import_banner") {
                            PresentationImportBannerCard(
                                state = importSt,
                                onPlayImported = {
                                    if (importSt.presentationUrl.isNotBlank()) {
                                        onOpenInstantPreview(
                                            importSt.title.ifBlank { "导入的演示" },
                                            importSt.presentationUrl,
                                            "draft",
                                            importSt.draftId,
                                            true
                                        )
                                    }
                                },
                                onStartSpeaker = {
                                    if (importSt.draftId.isNotBlank()) {
                                        viewModel.startSpeakerForTarget("draft", importSt.draftId, onOpenSpeaker)
                                    }
                                },
                                onRetry = viewModel::retryPresentationImport,
                                onDismiss = viewModel::dismissImportState
                            )
                        }
                    }

                    state.attachmentUploadMessage?.let { uploadMsg ->
                        item(key = "attachment_upload_banner") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.SheetWhite,
                                border = BorderStroke(0.8.dp, ZhixuColors.Hairline)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(15.dp),
                                        strokeWidth = 2.dp,
                                        color = ZhixuColors.CinnabarRed
                                    )
                                    Text(
                                        text = uploadMsg,
                                        fontSize = 12.5.sp,
                                        color = ZhixuColors.InkPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }

                    if (state.notice != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.LiveGreenWash,
                                border = BorderStroke(0.8.dp, ZhixuColors.LiveGreenBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(state.notice!!, color = ZhixuColors.LiveGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Icon(
                                        Lucide.X,
                                        contentDescription = "关闭提示",
                                        tint = ZhixuColors.LiveGreen,
                                        modifier = Modifier.size(15.dp).clickable { viewModel.clearNotice() }
                                    )
                                }
                            }
                        }
                    }

                    if (state.error != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(1.dp, ZhixuColors.NoticeBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(16.dp))
                                        Text(state.error!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                                    }
                                    Icon(
                                        Lucide.X,
                                        contentDescription = "关闭",
                                        tint = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.size(15.dp).clickable { viewModel.clearError() }
                                    )
                                }
                            }
                        }
                    }

                    items(filteredItems, key = { "${it.kind}:${it.id}" }, contentType = { "presentation_card" }) { item ->
                        val isBusy = state.busyItemId == item.id
                        val preferInstant = previewMode == DeckPreviewMode.INSTANT_WEB && item.supportsInstantWebPreview
                        val cardAction: (() -> Unit)? = when {
                            item.liveSession != null -> ({ onOpenSpeaker(item.liveSession.id) })
                            preferInstant -> ({ viewModel.openInstantPreview(item, onOpenInstantPreview) })
                            item.pdfExportable -> ({ viewModel.exportAndPreviewDeck(item, onOpenNativePdfPreview) })
                            item.notesPdfUrl != null -> ({ viewModel.openStandalonePdfNotes(item, onOpenNativePdfPreview) })
                            else -> null
                        }

                        ZhixuCard(
                            highlightBorder = item.liveSession != null,
                            onClick = cardAction,
                            onLongClick = { popupItem = item },
                            enabled = item.liveSession != null || (state.busyItemId == null && !state.isMutating)
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                // 16:9 Slide Cover
                                val coverShape = RoundedCornerShape(14.dp)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(16f / 9f)
                                        .clip(coverShape)
                                        .background(ZhixuColors.PanelBg)
                                        .border(0.6.dp, ZhixuColors.Hairline, coverShape)
                                ) {
                                    if (item.coverUrl.isNotBlank()) {
                                        val coverFullUrl = if (
                                            item.coverUrl.startsWith("http://") ||
                                            item.coverUrl.startsWith("https://")
                                        ) {
                                            item.coverUrl
                                        } else {
                                            baseUrl.trimEnd('/') + (if (item.coverUrl.startsWith("/")) item.coverUrl else "/${item.coverUrl}")
                                        }
                                        val coverRequest = remember(coverFullUrl, context) {
                                            ImageRequest.Builder(context)
                                                .data(coverFullUrl)
                                                .precision(Precision.INEXACT)
                                                .build()
                                        }
                                        AsyncImage(
                                            model = coverRequest,
                                            contentDescription = item.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }

                                    // Top tags overlay (live session badge left, topic category tag right)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (item.liveSession != null) {
                                            Surface(
                                                shape = CircleShape,
                                                color = ZhixuColors.LiveGreenWash
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    ZhixuLivePulseDot(color = ZhixuColors.LiveGreen, size = 6.dp)
                                                    Text(
                                                        text = "电脑播放中 · 第 ${item.liveSession.page + 1}/${item.liveSession.total} 页",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ZhixuColors.LiveGreen
                                                    )
                                                }
                                            }
                                        }

                                        Spacer(modifier = Modifier.weight(1f))

                                        if (item.topic.isNotBlank()) {
                                            Surface(
                                                shape = CircleShape,
                                                color = ZhixuColors.PaperBg.copy(alpha = 0.92f)
                                            ) {
                                                Text(
                                                    text = item.topic,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.InkPrimary,
                                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Title + Metadata Row (for non-live decks, whole card opens preview -> zero bottom button row)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(text = item.title, style = MaterialTheme.typography.titleMedium, lineHeight = 22.sp)
                                        Text(
                                            text = listOfNotNull(
                                                item.date.takeIf { it.isNotBlank() },
                                                item.statusLabel
                                            ).joinToString(" · "),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }

                                    if (item.liveSession == null) {
                                        if (item.notesPdfUrl != null && (item.supportsInstantWebPreview || item.pdfExportable)) {
                                            Surface(
                                                shape = RoundedCornerShape(8.dp),
                                                color = ZhixuColors.PanelBg,
                                                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .clickable(enabled = state.busyItemId == null) {
                                                        viewModel.openStandalonePdfNotes(item, onOpenNativePdfPreview)
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Lucide.FileText, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(12.dp))
                                                    Text("讲稿 PDF", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkPrimary)
                                                }
                                            }
                                        }
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .clickable { popupItem = item },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Lucide.EllipsisVertical,
                                                contentDescription = "更多操作",
                                                tint = ZhixuColors.InkMuted,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        if (cardAction != null) {
                                            Icon(
                                                imageVector = Lucide.ChevronRight,
                                                contentDescription = "打开预览",
                                                tint = ZhixuColors.InkMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }

                                if (isBusy && state.busyMessage != null) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ZhixuColors.CinnabarRed)
                                        Text(state.busyMessage!!, fontSize = 12.sp, color = ZhixuColors.CinnabarRed)
                                    }
                                }

                                // Live deck keeps the primary Sync Speaker action + optional lightweight icon shortcuts
                                if (item.liveSession != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ZhixuPrimaryButton(
                                            onClick = { onOpenSpeaker(item.liveSession.id) },
                                            chromeHeight = 36.dp
                                        ) {
                                            Icon(Lucide.Presentation, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Text("同步讲稿", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                                        }

                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (item.notesPdfUrl != null) {
                                                ZhixuIconButton(
                                                    icon = Lucide.FileText,
                                                    contentDescription = "离线读讲稿 PDF",
                                                    tint = ZhixuColors.InkMuted,
                                                    enabled = state.busyItemId == null,
                                                    onClick = { viewModel.openStandalonePdfNotes(item, onOpenNativePdfPreview) }
                                                )
                                            }
                                            if (item.supportsInstantWebPreview || item.pdfExportable) {
                                                ZhixuIconButton(
                                                    icon = Lucide.Eye,
                                                    contentDescription = if (preferInstant) "实时预览幻灯片" else "预览幻灯片 PDF",
                                                    tint = ZhixuColors.InkMuted,
                                                    enabled = state.busyItemId == null,
                                                    onClick = {
                                                        if (preferInstant) {
                                                            viewModel.openInstantPreview(item, onOpenInstantPreview)
                                                        } else {
                                                            viewModel.exportAndPreviewDeck(item, onOpenNativePdfPreview)
                                                        }
                                                    }
                                                )
                                            }
                                            ZhixuIconButton(
                                                icon = Lucide.EllipsisVertical,
                                                contentDescription = "更多操作",
                                                tint = ZhixuColors.InkMuted,
                                                onClick = { popupItem = item }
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

        ZhixuTopScrimHeader(
            onMeasuredHeightPx = { headerHeightPx = it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            headerContent()
        }
    }

    // Long-Press / Menu Action Popup Window
    popupItem?.let { item ->
        val preferInstant = previewMode == DeckPreviewMode.INSTANT_WEB && item.supportsInstantWebPreview
        Dialog(onDismissRequest = { popupItem = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = item.title,
                            fontFamily = ZhixuSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZhixuColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = listOfNotNull(
                                item.statusLabel,
                                item.topic.takeIf { it.isNotBlank() },
                                item.date.takeIf { it.isNotBlank() }
                            ).joinToString(" · "),
                            fontSize = 12.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }

                    ZhixuHairline()

                    if (item.supportsInstantWebPreview) {
                        DeckPopupRow(
                            icon = Lucide.Eye,
                            label = "实时交互预览",
                            sublabel = "高清逐页播放或交互幻灯片预览（支持全屏）",
                            onClick = {
                                popupItem = null
                                viewModel.openInstantPreview(item, onOpenInstantPreview)
                            }
                        )
                    }

                    if (item.pdfExportable) {
                        DeckPopupRow(
                            icon = Lucide.FileText,
                            label = "导出并预览 PDF",
                            sublabel = "渲染成高清 PDF 离线翻页查看",
                            onClick = {
                                popupItem = null
                                viewModel.exportAndPreviewDeck(item, onOpenNativePdfPreview)
                            }
                        )
                    }

                    if (item.liveSession != null) {
                        DeckPopupRow(
                            icon = Lucide.Presentation,
                            label = "进入同步讲稿",
                            sublabel = "实时同步电脑端当前页码与备注",
                            tint = ZhixuColors.LiveGreen,
                            onClick = {
                                popupItem = null
                                onOpenSpeaker(item.liveSession.id)
                            }
                        )
                    } else {
                        DeckPopupRow(
                            icon = Lucide.Presentation,
                            label = "开启手机讲稿",
                            sublabel = "为该演示建立同步控制与手机提词会话",
                            tint = ZhixuColors.InkPrimary,
                            onClick = {
                                popupItem = null
                                val target = if (item.kind == "draft") item.id else item.materialId.ifBlank { item.id }
                                viewModel.startSpeakerForTarget(item.kind, target, onOpenSpeaker)
                            }
                        )
                        DeckPopupRow(
                            icon = Lucide.BookOpen,
                            label = "查看讲稿",
                            sublabel = "读取内置逐页讲稿及 PDF / HTML / Word / MD 讲稿",
                            onClick = {
                                popupItem = null
                                viewModel.openDeckNotes(item, onOpenNativePdfPreview, onOpenLocalHtmlPreview)
                            }
                        )
                    }

                    if (item.notesPdfUrl != null) {
                        DeckPopupRow(
                            icon = Lucide.FileText,
                            label = "查看讲稿 PDF",
                            sublabel = "打开附带的独立讲稿文档",
                            onClick = {
                                popupItem = null
                                viewModel.openStandalonePdfNotes(item, onOpenNativePdfPreview)
                            }
                        )
                    }

                    if (item.kind == "draft") {
                        DeckPopupRow(
                            icon = Lucide.Paperclip,
                            label = "添加附件",
                            sublabel = "上传文件保存为草稿附件（不转换为演示页面）",
                            tint = ZhixuColors.InkPrimary,
                            onClick = {
                                popupItem = null
                                pendingAttachmentDraft = item
                                attachDraftFileLauncher.launch(arrayOf("*/*"))
                            }
                        )
                    }

                    ZhixuHairline()

                    if (item.kind == "draft") {
                        DeckPopupRow(
                            icon = Lucide.Trash2,
                            label = "删除草稿",
                            sublabel = "移入回收站，可在 3 天内恢复",
                            tint = ZhixuColors.CinnabarRed,
                            onClick = {
                                popupItem = null
                                confirmDeleteDraft = item
                            }
                        )
                    } else {
                        DeckPopupRow(
                            icon = Lucide.Trash2,
                            label = "下架或删除演示文稿",
                            sublabel = "选择撤回至回收站，或仅从已发布列表隐藏",
                            tint = ZhixuColors.CinnabarRed,
                            onClick = {
                                popupItem = null
                                confirmPublishedAction = item
                            }
                        )
                    }
                }
            }
        }
    }

    // Built-in Slide-by-Slide Speaker Notes Popup
    state.notesDialog?.let { dialog ->
        var showNotesFontBar by remember(dialog.item.id) { mutableStateOf(false) }
        Dialog(
            onDismissRequest = viewModel::dismissDeckNotes,
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ZhixuColors.PaperBg,
                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 28.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 640.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = dialog.item.title,
                                fontFamily = ZhixuSerif,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZhixuColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val subtitleText = when {
                                dialog.isLoading -> "正在扫描逐页讲稿与关联文档…"
                                else -> listOfNotNull(
                                    dialog.pdfNotes.takeIf { it.isNotEmpty() }?.let { "${it.size} 份 PDF" },
                                    dialog.htmlNotes.takeIf { it.isNotEmpty() }?.let { "${it.size} 份文档讲稿" },
                                    dialog.slides.takeIf { it.isNotEmpty() }?.let { "${it.size} 页内置讲稿" }
                                ).joinToString(" · ").ifBlank { "未发现讲稿内容" }
                            }
                            Text(
                                text = subtitleText,
                                fontSize = 12.sp,
                                color = ZhixuColors.InkMuted
                            )
                        }
                        if (!dialog.isLoading && dialog.slides.isNotEmpty()) {
                            ZhixuIconButton(
                                icon = Lucide.SlidersHorizontal,
                                contentDescription = "字号设置",
                                tint = if (showNotesFontBar) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                onClick = { showNotesFontBar = !showNotesFontBar }
                            )
                        }
                        if (!dialog.isLoading && dialog.slides.any { it.notes.isNotBlank() }) {
                            ZhixuLightButton(
                                onClick = {
                                    val md = PresentationsViewModel.buildDeckNotesMarkdown(dialog.item.title, dialog.slides)
                                    val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                                    val safeName = dialog.item.title.replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_-]+"), "_").trim('_').ifBlank { "deck_notes" }.take(32)
                                    val outFile = File(dir, "${safeName}_讲稿.md")
                                    outFile.writeText(md)
                                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/markdown"
                                        putExtra(Intent.EXTRA_STREAM, uri)
                                        putExtra(Intent.EXTRA_SUBJECT, "${dialog.item.title} 讲稿")
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "分享讲稿 Markdown"))
                                },
                                chromeHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 9.dp)
                            ) {
                                Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("导出 MD", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        ZhixuIconButton(
                            icon = Lucide.X,
                            contentDescription = "关闭讲稿",
                            onClick = viewModel::dismissDeckNotes
                        )
                    }

                    if (showNotesFontBar && !dialog.isLoading && dialog.slides.isNotEmpty()) {
                        ZhixuHairline()
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ZhixuColors.PanelBg)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "讲稿字号 · ${builtinFontSp.roundToInt()}sp",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ZhixuLightButton(
                                    onClick = { viewModel.adjustBuiltinFont(-1f) },
                                    chromeHeight = 30.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text("A− 缩小", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                ZhixuLightButton(
                                    onClick = { viewModel.adjustBuiltinFont(+1f) },
                                    chromeHeight = 30.dp,
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text("A+ 放大", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    ZhixuHairline()

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .padding(14.dp)
                    ) {
                        when {
                            dialog.isLoading -> {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                                }
                            }
                            dialog.error != null -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(dialog.error, color = ZhixuColors.CinnabarRed, fontSize = 13.sp)
                                    ZhixuPrimaryButton(onClick = {
                                        viewModel.openDeckNotes(dialog.item, onOpenNativePdfPreview, onOpenLocalHtmlPreview)
                                    }) {
                                        Text("重试加载讲稿", fontSize = 12.5.sp)
                                    }
                                }
                            }
                            dialog.pdfNotes.isEmpty() && dialog.htmlNotes.isEmpty() && dialog.slides.isEmpty() -> {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = if (dialog.filteredOutPaperCount > 0) {
                                            "未发现讲稿文件（已自动排除 ${dialog.filteredOutPaperCount} 份引用论文原文）。"
                                        } else {
                                            "未发现该演示文稿关联的逐页讲稿或文档。"
                                        },
                                        fontSize = 13.5.sp,
                                        color = ZhixuColors.InkPrimary
                                    )
                                }
                            }
                            else -> {
                                SelectionContainer {
                                    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        if (dialog.pdfNotes.isNotEmpty()) {
                                            item {
                                                Text(
                                                    text = "PDF 讲稿文件（${dialog.pdfNotes.size}）",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.InkMuted
                                                )
                                            }
                                            items(dialog.pdfNotes, key = { it.key }) { pdf ->
                                                val opening = dialog.openingPdfKey == pdf.key
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = ZhixuColors.SheetWhite,
                                                    border = BorderStroke(0.8.dp, ZhixuColors.RedWashBorder),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable(enabled = dialog.openingPdfKey == null) {
                                                            viewModel.openPdfNote(dialog.item, pdf, onOpenNativePdfPreview)
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(36.dp)
                                                                .clip(RoundedCornerShape(9.dp))
                                                                .background(ZhixuColors.RedWash),
                                                            contentAlignment = Alignment.Center
                                                        ) {
                                                            if (opening) {
                                                                CircularProgressIndicator(
                                                                    modifier = Modifier.size(16.dp),
                                                                    strokeWidth = 2.dp,
                                                                    color = ZhixuColors.CinnabarRed
                                                                )
                                                            } else {
                                                                Icon(
                                                                    imageVector = Lucide.FileText,
                                                                    contentDescription = null,
                                                                    tint = ZhixuColors.CinnabarRed,
                                                                    modifier = Modifier.size(18.dp)
                                                                )
                                                            }
                                                        }
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = pdf.name,
                                                                fontSize = 13.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = ZhixuColors.InkPrimary,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = listOfNotNull(
                                                                    pdf.pages?.let { "${it} 页" },
                                                                    if (opening) "正在缓存并打开…" else "点击全屏原生阅读"
                                                                ).joinToString(" · "),
                                                                fontSize = 11.5.sp,
                                                                color = ZhixuColors.InkMuted
                                                            )
                                                        }
                                                        Icon(
                                                            imageVector = Lucide.ChevronRight,
                                                            contentDescription = null,
                                                            tint = ZhixuColors.InkMuted,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (dialog.htmlNotes.isNotEmpty()) {
                                            item {
                                                Text(
                                                    text = "网页 / 文档讲稿（${dialog.htmlNotes.size}）",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.InkMuted,
                                                    modifier = Modifier.padding(top = if (dialog.pdfNotes.isNotEmpty()) 4.dp else 0.dp)
                                                )
                                            }
                                            items(dialog.htmlNotes, key = { it.key }) { doc ->
                                                val docTag = when (doc.format.lowercase()) {
                                                    "docx" -> "Word"
                                                    "markdown" -> "MD"
                                                    "text" -> "TXT"
                                                    else -> "HTML"
                                                }
                                                Surface(
                                                    shape = RoundedCornerShape(12.dp),
                                                    color = ZhixuColors.SheetWhite,
                                                    border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .clickable {
                                                            viewModel.dismissDeckNotes()
                                                            onOpenLocalHtmlPreview("${dialog.item.title} · ${doc.name}", doc.localFile)
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.fillMaxWidth().padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                    ) {
                                                        ZhixuFormatBadge(label = docTag, isRedAccent = false)
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                text = doc.name,
                                                                fontSize = 13.5.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                color = ZhixuColors.InkPrimary,
                                                                maxLines = 2,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                text = "已缓存 · 点击进入排版阅读",
                                                                fontSize = 11.5.sp,
                                                                color = ZhixuColors.InkMuted
                                                            )
                                                        }
                                                        Icon(
                                                            imageVector = Lucide.ChevronRight,
                                                            contentDescription = null,
                                                            tint = ZhixuColors.InkMuted,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                        if (dialog.slides.isNotEmpty()) {
                                            item {
                                                Text(
                                                    text = "内置逐页讲稿（${dialog.slides.size} 页）",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.InkMuted,
                                                    modifier = Modifier.padding(
                                                        top = if (dialog.pdfNotes.isNotEmpty() || dialog.htmlNotes.isNotEmpty()) 4.dp else 0.dp
                                                    )
                                                )
                                            }
                                        }
                                        itemsIndexed(dialog.slides, key = { idx, s -> "${s.id}_$idx" }) { idx, slide ->
                                            Surface(
                                                shape = RoundedCornerShape(12.dp),
                                                color = ZhixuColors.SheetWhite,
                                                border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                                                modifier = Modifier.fillMaxWidth()
                                            ) {
                                                Column(
                                                    modifier = Modifier.padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(5.dp)
                                                ) {
                                                    Text(
                                                        text = "第 ${idx + 1} 页 · ${slide.title.ifBlank { "无标题页面" }}",
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ZhixuColors.CinnabarRed
                                                    )
                                                    Text(
                                                        text = slide.notes.trim().ifEmpty { "（本页暂未填写讲稿）" },
                                                        fontSize = builtinFontSp.sp,
                                                        lineHeight = (builtinFontSp * 1.55f).sp,
                                                        color = if (slide.notes.isNotBlank()) ZhixuColors.InkPrimary else ZhixuColors.InkMuted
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
            }
        }
    }

    // Confirm Delete Draft
    confirmDeleteDraft?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDeleteDraft = null },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("删除草稿「${item.title}」？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "草稿将被移入回收站并在服务器保留 3 天，期间可从网页端恢复。",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteDraft = null
                        viewModel.deleteDraft(item)
                    }
                ) {
                    Text("移入回收站", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteDraft = null }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }

    // Published Material: Choose Withdraw + Trash OR Unpublish Only
    confirmPublishedAction?.let { item ->
        Dialog(onDismissRequest = { confirmPublishedAction = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("处理已发布演示文稿", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "《${item.title}》当前为已发布状态，你可以选择：",
                        fontSize = 13.sp,
                        color = ZhixuColors.InkMuted
                    )
                    DeckPopupRow(
                        icon = Lucide.Trash2,
                        label = "撤回并移入回收站",
                        sublabel = "从已发布列表中移除，并将稿件移入 3 天回收站",
                        tint = ZhixuColors.CinnabarRed,
                        onClick = {
                            confirmPublishedAction = null
                            viewModel.withdrawAndDeletePublished(item)
                        }
                    )
                    DeckPopupRow(
                        icon = Lucide.EyeOff,
                        label = "仅下架隐藏",
                        sublabel = "从公开演示列表隐藏，保留版本便于后续重新上架",
                        tint = ZhixuColors.InkPrimary,
                        onClick = {
                            confirmPublishedAction = null
                            viewModel.unpublishPublished(item)
                        }
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = { confirmPublishedAction = null }) {
                            Text("取消", color = ZhixuColors.InkMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckPopupRow(
    icon: ImageVector,
    label: String,
    sublabel: String? = null,
    tint: Color = ZhixuColors.InkPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = tint)
            if (!sublabel.isNullOrBlank()) {
                Text(sublabel, fontSize = 11.5.sp, color = ZhixuColors.InkMuted, lineHeight = 15.sp)
            }
        }
    }
}

@Composable
private fun PresentationImportBannerCard(
    state: PresentationImportState,
    onPlayImported: () -> Unit,
    onStartSpeaker: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val (bgColor, borderColor, accentColor) = when (state.phase) {
        PresentationImportPhase.SUCCESS -> Triple(ZhixuColors.LiveGreenWash, ZhixuColors.LiveGreenBorder, ZhixuColors.LiveGreen)
        PresentationImportPhase.ERROR -> Triple(ZhixuColors.RedWash, ZhixuColors.NoticeBorder, ZhixuColors.CinnabarRed)
        else -> Triple(ZhixuColors.SheetWhite, ZhixuColors.ButtonBorder, ZhixuColors.CinnabarRed)
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(0.9.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    when (state.phase) {
                        PresentationImportPhase.SUCCESS -> Icon(
                            Lucide.Check,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        PresentationImportPhase.ERROR -> Icon(
                            Lucide.CircleAlert,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(16.dp)
                        )
                        else -> CircularProgressIndicator(
                            modifier = Modifier.size(15.dp),
                            strokeWidth = 2.dp,
                            color = accentColor
                        )
                    }
                    val headline = when (state.phase) {
                        PresentationImportPhase.CREATING_DRAFT -> "正在创建草稿…"
                        PresentationImportPhase.UPLOADING -> {
                            val total = state.totalBytes.coerceAtLeast(1L)
                            val pct = ((state.bytesUploaded * 100L) / total).coerceIn(0L, 100L)
                            "正在上传演示… $pct%（${formatImportBytes(state.bytesUploaded)} / ${formatImportBytes(total)}）"
                        }
                        PresentationImportPhase.CONVERTING -> "正在转换演示…"
                        PresentationImportPhase.SUCCESS -> {
                            val fmtTag = state.format.uppercase(Locale.US).takeIf { it.isNotBlank() }
                            val pageTag = if (state.pages > 0) "共 ${state.pages} 页" else "已生成高清页面与封面"
                            listOfNotNull("导入完成", pageTag, fmtTag).joinToString(" · ")
                        }
                        PresentationImportPhase.ERROR -> "导入失败"
                    }
                    Text(
                        text = headline,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = accentColor
                    )
                }
                if (state.phase == PresentationImportPhase.SUCCESS || state.phase == PresentationImportPhase.ERROR) {
                    Icon(
                        Lucide.X,
                        contentDescription = "关闭",
                        tint = accentColor,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable(onClick = onDismiss)
                    )
                }
            }

            Text(
                text = state.fileName,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = ZhixuColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            when (state.phase) {
                PresentationImportPhase.CREATING_DRAFT -> {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = ZhixuColors.CinnabarRed,
                        trackColor = ZhixuColors.Hairline
                    )
                    Text(
                        text = "支持 .pdf / .ppt / .pptx · 上限 200 MB、150 页",
                        fontSize = 11.5.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
                PresentationImportPhase.UPLOADING -> {
                    val fraction = (state.bytesUploaded.toFloat() / state.totalBytes.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { fraction },
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = ZhixuColors.CinnabarRed,
                        trackColor = ZhixuColors.Hairline
                    )
                    Text(
                        text = "上传完成后将自动转换高清页面与首页封面",
                        fontSize = 11.5.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
                PresentationImportPhase.CONVERTING -> {
                    LinearProgressIndicator(
                        modifier = Modifier.fillMaxWidth().clip(CircleShape),
                        color = ZhixuColors.CinnabarRed,
                        trackColor = ZhixuColors.Hairline
                    )
                    Text(
                        text = "正在逐页转换并生成封面，页数较多时请稍候…",
                        fontSize = 11.5.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
                PresentationImportPhase.SUCCESS -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ZhixuPrimaryButton(
                            onClick = onPlayImported,
                            enabled = state.presentationUrl.isNotBlank(),
                            chromeHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Lucide.Play, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("立即播放", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                        ZhixuLightButton(
                            onClick = onStartSpeaker,
                            enabled = state.draftId.isNotBlank(),
                            chromeHeight = 34.dp,
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) {
                            Icon(Lucide.Presentation, contentDescription = null, modifier = Modifier.size(13.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("手机讲稿", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
                PresentationImportPhase.ERROR -> {
                    if (!state.errorMessage.isNullOrBlank()) {
                        Text(
                            text = state.errorMessage,
                            fontSize = 12.sp,
                            color = ZhixuColors.CinnabarRed
                        )
                    }
                    if (!state.cachedFilePath.isNullOrBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ZhixuLightButton(
                                onClick = onRetry,
                                activeTint = true,
                                chromeHeight = 32.dp,
                                contentPadding = PaddingValues(horizontal = 12.dp)
                            ) {
                                Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(13.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重试导入", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatImportBytes(bytes: Long): String = when {
    bytes >= 1024L * 1024L -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024f)
    else -> "$bytes B"
}
