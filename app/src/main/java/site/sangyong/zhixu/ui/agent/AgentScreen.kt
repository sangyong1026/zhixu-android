package site.sangyong.zhixu.ui.agent

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.webkit.MimeTypeMap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.AlertDialog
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Copy
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Globe
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Play
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Redo2
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.Square
import com.composables.icons.lucide.SquarePen
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.Undo2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuBrandMark
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuLivePulseDot
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import site.sangyong.zhixu.data.model.AgentContextWindowDto
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentHistoryDto
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.model.AgentStepItem
import site.sangyong.zhixu.data.model.AgentSurfaceStatusItem
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentTurnDto
import site.sangyong.zhixu.data.model.AgentWebSourceItem
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AgentScreen(
    coordinator: AgentSessionCoordinator,
    repo: ZhixuRepository,
    baseUrl: String,
    isStandaloneModal: Boolean,
    scrollToBottomNonce: Int = 0,
    onBack: (() -> Unit)? = null,
    onOpenWebPreview: (title: String, url: String, draftId: String, localHtmlPath: String) -> Unit,
    onOpenNativePdfPreview: (title: String, localPdf: File) -> Unit
) {
    val state by remember(coordinator) {
        coordinator.uiState.map { it.copy(composerText = "") }.distinctUntilChanged()
    }.collectAsState(initial = coordinator.uiState.value.copy(composerText = ""))
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current

    var showHistorySheet by remember { mutableStateOf(false) }
    var showAttachmentSheet by remember { mutableStateOf(false) }
    var showContextDialog by remember { mutableStateOf(false) }
    var deleteConfirmTarget by remember { mutableStateOf<AgentConversationSummary?>(null) }
    var zoomedImageInfo by remember { mutableStateOf<Pair<String, String>?>(null) }
    var inspectedTurnTask by remember { mutableStateOf<AgentTaskDto?>(null) }
    var inspectedLoadingId by remember { mutableStateOf<String?>(null) }
    var busyArtifactId by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        coordinator.bootstrapIfNeeded()
    }

    LaunchedEffect(state.noticeMessage) {
        if (!state.noticeMessage.isNullOrBlank()) {
            delay(3200L)
            coordinator.clearNotice()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coordinator.refreshCapabilitiesIfStale()
                coordinator.refreshConversationsIfStale()
                coordinator.resyncActiveTaskOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val latestTaskId = state.latestTask?.id
    val turnsCount = state.thread?.turns?.size ?: 0
    val density = LocalDensity.current
    val nearBottomThresholdPx = with(density) { 96.dp.toPx() }
    val isNearBottom by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val total = info.totalItemsCount
            if (total == 0) return@derivedStateOf true
            val lastVisible = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
            lastVisible.index >= total - 1 &&
                (lastVisible.offset + lastVisible.size - info.viewportEndOffset) <= nearBottomThresholdPx
        }
    }
    var autoScrollEnabled by remember { mutableStateOf(true) }

    LaunchedEffect(listState.isScrollInProgress, isNearBottom) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
        if (listState.isScrollInProgress && !isNearBottom) {
            autoScrollEnabled = false
        } else if (isNearBottom) {
            autoScrollEnabled = true
        }
    }

    suspend fun scrollToConversationBottom(animate: Boolean) {
        val total = listState.layoutInfo.totalItemsCount
        if (total <= 0) return
        val lastIdx = total - 1
        if (animate) {
            listState.animateScrollToItem(lastIdx)
        } else {
            listState.scrollToItem(lastIdx)
        }
        val info = listState.layoutInfo
        val lastItem = info.visibleItemsInfo.lastOrNull { it.index == lastIdx } ?: return
        val remaining = (lastItem.offset + lastItem.size) - info.viewportEndOffset
        if (remaining > 0) {
            if (animate) {
                listState.animateScrollBy(remaining.toFloat())
            } else {
                val offset = (lastItem.size - info.viewportSize.height).coerceAtLeast(0)
                listState.scrollToItem(lastIdx, scrollOffset = offset)
            }
        }
    }

    LaunchedEffect(latestTaskId) {
        if (latestTaskId != null) {
            autoScrollEnabled = true
            scrollToConversationBottom(animate = false)
        }
    }

    LaunchedEffect(scrollToBottomNonce) {
        if (scrollToBottomNonce > 0) {
            autoScrollEnabled = true
            scrollToConversationBottom(animate = true)
        }
    }

    LaunchedEffect(latestTaskId, turnsCount, state.streamingReply.length / 32, state.liveSurfaces.size) {
        if (state.latestTask != null && autoScrollEnabled && !listState.isScrollInProgress) {
            scrollToConversationBottom(animate = true)
        }
    }

    val containerModifier = Modifier
        .fillMaxSize()
        .background(ZhixuColors.PaperBg)
        .then(if (isStandaloneModal) Modifier.statusBarsPadding().navigationBarsPadding() else Modifier)
        .imePadding()

    Column(modifier = containerModifier) {
        // 1. Warm Editorial Top Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isStandaloneModal && onBack != null) {
                ZhixuIconButton(
                    icon = Lucide.ChevronLeft,
                    contentDescription = "返回论文",
                    onClick = onBack
                )
            } else {
                ZhixuIconButton(
                    icon = Lucide.History,
                    contentDescription = "历史对话",
                    onClick = {
                        coordinator.refreshConversations()
                        showHistorySheet = true
                    }
                )
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
            ) {
                Text(
                    text = state.thread?.title?.ifBlank { null }
                        ?: state.latestTask?.title?.ifBlank { null }
                        ?: "AI 助手",
                    fontFamily = ZhixuSerif,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val isRunning = state.latestTask?.state == "running"
                val subtitle = when {
                    isRunning -> AgentOutputParser.stageLabel(state.latestTask!!.stage, state.latestTask!!.activity)
                    state.thread?.draft != null -> "演示草稿 · ${state.thread!!.draft!!.slideCount} 页"
                    else -> "研究分析 · 图表绘制 · 演示生成"
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (isRunning) {
                        Box(
                            modifier = Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(ZhixuColors.CinnabarRed)
                        )
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isRunning) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Quiet Context Meter Pill (shown only once valid token telemetry exists)
            val ctx = state.liveContextWindow
            if (ctx != null && ctx.isValid) {
                val pctRatio = ctx.ratioPercent
                val ctxBg = when {
                    pctRatio >= 95.0 -> ZhixuColors.RedWash
                    pctRatio >= 80.0 -> ZhixuColors.PausedAmberWash
                    else -> ZhixuColors.PanelBg
                }
                val ctxFg = when {
                    pctRatio >= 95.0 -> ZhixuColors.CinnabarRed
                    pctRatio >= 80.0 -> ZhixuColors.PausedAmber
                    else -> ZhixuColors.InkPrimary
                }
                Surface(
                    shape = CircleShape,
                    color = ctxBg,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable { showContextDialog = true }
                ) {
                    Text(
                        text = ctx.formattedPercent,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ctxFg,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (isStandaloneModal) {
                ZhixuIconButton(
                    icon = Lucide.History,
                    contentDescription = "历史对话",
                    onClick = {
                        coordinator.refreshConversations()
                        showHistorySheet = true
                    }
                )
            }

            ZhixuIconButton(
                icon = Lucide.SquarePen,
                contentDescription = "新对话",
                tint = ZhixuColors.CinnabarRed,
                onClick = { coordinator.startNewConversation(keepAttachments = false) }
            )
        }

        ZhixuHairline()

        // 2. Notice / Error Banners
        val notice = state.noticeMessage
        androidx.compose.animation.AnimatedVisibility(
            visible = !notice.isNullOrBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = ZhixuColors.LiveGreenWash,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 7.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(notice.orEmpty(), fontSize = 12.sp, color = ZhixuColors.LiveGreen, modifier = Modifier.weight(1f))
                        Icon(
                            Lucide.X,
                            contentDescription = "关闭提示",
                            tint = ZhixuColors.LiveGreen,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { coordinator.clearNotice() }
                        )
                    }
                }
                ZhixuHairline()
            }
        }

        val err = state.errorMessage
        androidx.compose.animation.AnimatedVisibility(
            visible = !err.isNullOrBlank(),
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = ZhixuColors.RedWash,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(15.dp))
                            Text(err.orEmpty(), fontSize = 12.sp, color = ZhixuColors.CinnabarRed)
                        }
                        Icon(
                            Lucide.X,
                            contentDescription = "关闭错误",
                            tint = ZhixuColors.CinnabarRed,
                            modifier = Modifier
                                .size(16.dp)
                                .clickable { coordinator.clearError() }
                        )
                    }
                }
                ZhixuHairline()
            }
        }

        // 3. Editorial Conversation Stream (bubble-free AI turns on warm paper)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            if (state.isLoadingThread) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                }
            } else {
                val activeTask = state.latestTask
                val olderTurns = remember(state.thread?.turns, activeTask?.id) {
                    state.thread?.turns.orEmpty().filter { it.id != activeTask?.id }
                }

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (activeTask == null) {
                        item(contentType = "empty") {
                            EmptyConversationStarter(
                                state = state,
                                onQuickPrompt = { prompt ->
                                    coordinator.updateComposerText(prompt)
                                    coordinator.sendMessage()
                                }
                            )
                        }
                    } else {
                        val canFollowUpUi = state.aiEnabled &&
                            state.uiContextAvailable &&
                            !state.activeConversationId.isNullOrBlank()
                        items(olderTurns, key = { it.id }, contentType = { "history_turn" }) { turn ->
                            HistoryTurnBlock(
                                turn = turn,
                                isLoadingResults = inspectedLoadingId == turn.id,
                                canFollowUpUiContext = canFollowUpUi,
                                webSources = state.turnWebSourcesCache[turn.id].orEmpty(),
                                hasCachedWebSources = state.turnWebSourcesCache.containsKey(turn.id),
                                onEnsureWebSources = { coordinator.ensureTurnWebSources(turn.id) },
                                onAttachUiContext = coordinator::attachUiContext,
                                onViewResults = {
                                    scope.launch {
                                        inspectedLoadingId = turn.id
                                        runCatching { coordinator.loadTurnTaskDetail(turn.id) }
                                            .onSuccess { inspectedTurnTask = it }
                                        inspectedLoadingId = null
                                    }
                                }
                            )
                        }

                        item(key = "active_${activeTask.id}", contentType = "active_turn") {
                            ActiveTaskTurnBlock(
                                task = activeTask,
                                effectiveState = state.thread?.turns?.find { it.id == activeTask.id }?.effectiveState,
                                streamingReply = state.streamingReply,
                                draft = state.thread?.draft,
                                outline = state.thread?.outline,
                                history = state.thread?.history ?: AgentHistoryDto(),
                                baseUrl = baseUrl,
                                liveSurfaces = state.liveSurfaces,
                                liveSurfaceStatuses = state.liveSurfaceStatuses,
                                isSending = state.isSending,
                                isCancelling = state.isCancelling,
                                isRetrying = state.isRetrying,
                                isApplyingHistory = state.isApplyingHistory,
                                isPreparingPreview = state.isPreparingPreview,
                                busyArtifactId = busyArtifactId,
                                canFollowUpUiContext = canFollowUpUi,
                                onAttachUiContext = coordinator::attachUiContext,
                                onStop = { coordinator.cancelCurrentTask() },
                                onRetry = { coordinator.retryCurrentTask() },
                                onZoomImage = { name, url -> zoomedImageInfo = name to url },
                                onOpenHtmlArtifact = { file ->
                                    scope.launch {
                                        busyArtifactId = file.id
                                        runCatching {
                                            coordinator.downloadArtifactToCache(file, activeTask.id)
                                        }.onSuccess { localFile ->
                                            busyArtifactId = null
                                            onOpenWebPreview(file.name, "", "", localFile.absolutePath)
                                        }.onFailure {
                                            busyArtifactId = null
                                        }
                                    }
                                },
                                onDownloadAndOpenArtifact = { file ->
                                    scope.launch {
                                        busyArtifactId = file.id
                                        runCatching {
                                            coordinator.downloadArtifactToCache(file, activeTask.id)
                                        }.onSuccess { localFile ->
                                            busyArtifactId = null
                                            openOrShareLocalFile(context, localFile, file.name)
                                        }.onFailure {
                                            busyArtifactId = null
                                        }
                                    }
                                },
                                onDownloadCsvResult = {
                                    scope.launch {
                                        busyArtifactId = "csv_${activeTask.id}"
                                        runCatching {
                                            coordinator.downloadCsvMeanResult(activeTask.id)
                                        }.onSuccess { localFile ->
                                            busyArtifactId = null
                                            openOrShareLocalFile(context, localFile, "mean-result.csv")
                                        }.onFailure {
                                            busyArtifactId = null
                                        }
                                    }
                                },
                                onInstantDraftPreview = { draftId ->
                                    scope.launch {
                                        runCatching {
                                            coordinator.requestInstantDraftPreview(draftId)
                                        }.onSuccess { (t, url) ->
                                            onOpenWebPreview(t, url, draftId, "")
                                        }
                                    }
                                },
                                onPdfDraftPreview = { draftId ->
                                    scope.launch {
                                        runCatching {
                                            coordinator.requestPdfDraftPreview(draftId)
                                        }.onSuccess { (t, pdfFile) ->
                                            onOpenNativePdfPreview(t, pdfFile)
                                        }
                                    }
                                },
                                onUndoRedo = { dir -> coordinator.undoOrRedoDraft(dir) },
                                onSurfaceAction = { action -> coordinator.handleSurfaceAction(action) }
                            )
                        }
                    }
                }
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = !state.isLoadingThread && state.latestTask != null && !isNearBottom,
                enter = fadeIn() + scaleIn(initialScale = 0.85f),
                exit = fadeOut() + scaleOut(targetScale = 0.85f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp)
            ) {
                val isStreamingNow = state.latestTask?.state == "running"
                if (isStreamingNow) {
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.SheetWhite,
                        border = BorderStroke(0.8.dp, ZhixuColors.RedWashBorder),
                        modifier = Modifier
                            .height(34.dp)
                            .shadow(
                                elevation = 4.dp,
                                shape = CircleShape,
                                ambientColor = ZhixuColors.ShadowAmbient,
                                spotColor = ZhixuColors.ShadowSpot
                            )
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    autoScrollEnabled = true
                                    scrollToConversationBottom(animate = true)
                                }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            ZhixuLivePulseDot(color = ZhixuColors.CinnabarRed, size = 6.dp)
                            Text(
                                text = "新内容",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkPrimary
                            )
                            Icon(
                                imageVector = Lucide.ArrowDown,
                                contentDescription = "回到底部",
                                tint = ZhixuColors.CinnabarRed,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                } else {
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.SheetWhite,
                        border = BorderStroke(0.8.dp, ZhixuColors.ButtonBorder),
                        modifier = Modifier
                            .size(36.dp)
                            .shadow(
                                elevation = 4.dp,
                                shape = CircleShape,
                                ambientColor = ZhixuColors.ShadowAmbient,
                                spotColor = ZhixuColors.ShadowSpot
                            )
                            .clip(CircleShape)
                            .clickable {
                                scope.launch {
                                    autoScrollEnabled = true
                                    scrollToConversationBottom(animate = true)
                                }
                            }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Lucide.ArrowDown,
                                contentDescription = "回到底部",
                                tint = ZhixuColors.InkPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        // 4. Floating Unified White Composer Pill directly on warm paper
        EditorialComposerDock(
            state = state,
            coordinator = coordinator,
            onOpenAttachments = { showAttachmentSheet = true },
            onToggleWebSearch = coordinator::toggleWebSearch,
            onClearUiContext = coordinator::clearUiContext,
            onTogglePaperScope = { paperId, fallbackPage -> coordinator.togglePaperScope(paperId, fallbackPage) },
            onRemovePaper = coordinator::removePaper,
            onRemoveAnnotation = coordinator::removeAnnotation,
            onRemoveFile = coordinator::removeAttachedFile,
            onClearVisualIntent = coordinator::clearVisualIntent,
            onClearResearchLayout = coordinator::clearResearchLayout,
            onUpdateComposerText = coordinator::updateComposerText,
            onSend = coordinator::sendMessage,
            onCancel = coordinator::cancelCurrentTask
        )
    }

    // History Drawer Sheet (Editorial Paper + Apple HIG grouped list)
    if (showHistorySheet) {
        val historySheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showHistorySheet = false },
            sheetState = historySheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.82f)
                    .padding(horizontal = 18.dp)
                    .padding(bottom = 20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "历史对话",
                        fontFamily = ZhixuSerif,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZhixuColors.InkPrimary
                    )
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.InkPrimary,
                        modifier = Modifier
                            .height(34.dp)
                            .clip(CircleShape)
                            .clickable {
                                coordinator.startNewConversation(keepAttachments = false)
                                showHistorySheet = false
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Lucide.Plus, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                            Text("新对话", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                        }
                    }
                }

                // Soft 40dp recessed linen search capsule
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = ZhixuColors.PanelBg,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Lucide.Search, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (state.historySearchQuery.isEmpty()) {
                                Text("搜索历史对话…", fontSize = 13.5.sp, color = ZhixuColors.InkSubtle)
                            }
                            BasicTextField(
                                value = state.historySearchQuery,
                                onValueChange = coordinator::updateHistorySearch,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 13.5.sp,
                                    color = ZhixuColors.InkPrimary
                                ),
                                cursorBrush = SolidColor(ZhixuColors.CinnabarRed),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (state.historySearchQuery.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .clip(CircleShape)
                                    .clickable { coordinator.updateHistorySearch("") },
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(Lucide.X, contentDescription = "清除搜索", tint = ZhixuColors.InkMuted, modifier = Modifier.size(14.dp))
                            }
                        }
                    }
                }

                val q = state.historySearchQuery.trim().lowercase()
                val itemsList = state.conversations.filter { conv ->
                    q.isEmpty() ||
                        conv.title.lowercase().contains(q) ||
                        conv.conversationTitle.orEmpty().lowercase().contains(q)
                }

                if (state.isLoadingConversations && itemsList.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                    }
                } else if (itemsList.isEmpty()) {
                    Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (q.isEmpty()) "对话与生成记录会保存在这里。" else "没有匹配的对话。",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                } else {
                    val todayStartSec = remember { startOfTodayEpochSec() }
                    val sevenDaysAgoSec = todayStartSec - 6.0 * 86400.0
                    val groupedBuckets = remember(itemsList, todayStartSec) {
                        val today = itemsList.filter { it.updated >= todayStartSec }
                        val recent = itemsList.filter { it.updated < todayStartSec && it.updated >= sevenDaysAgoSec }
                        val earlier = itemsList.filter { it.updated < sevenDaysAgoSec }
                        listOf("今天" to today, "近 7 天" to recent, "更早" to earlier)
                            .filter { it.second.isNotEmpty() }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        items(groupedBuckets, key = { it.first }) { (bucketTitle, bucketItems) ->
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    text = bucketTitle,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZhixuColors.InkMuted,
                                    modifier = Modifier.padding(horizontal = 4.dp)
                                )

                                val groupShape = RoundedCornerShape(18.dp)
                                Surface(
                                    shape = groupShape,
                                    color = ZhixuColors.SheetWhite,
                                    border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                                    shadowElevation = 0.dp,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .shadow(
                                            elevation = 1.5.dp,
                                            shape = groupShape,
                                            ambientColor = ZhixuColors.ShadowAmbient,
                                            spotColor = ZhixuColors.ShadowSpot
                                        )
                                ) {
                                    Column {
                                        bucketItems.forEachIndexed { idx, conv ->
                                            if (idx > 0) {
                                                ZhixuHairline(modifier = Modifier.padding(horizontal = 16.dp))
                                            }
                                            val isSelected = state.activeConversationId == conv.conversationId
                                            val canDelete = conv.state != "running" && state.deletingConversationId != conv.conversationId
                                            val dotColor = when (conv.state) {
                                                "running" -> ZhixuColors.CinnabarRed
                                                "failed", "paused" -> ZhixuColors.PausedAmber
                                                "answered", "ready", "applied" -> ZhixuColors.LiveGreen
                                                else -> ZhixuColors.InkSubtle
                                            }

                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(IntrinsicSize.Min)
                                                    .background(
                                                        if (isSelected) ZhixuColors.RedWash.copy(alpha = 0.55f) else Color.Transparent
                                                    )
                                                    .clickable {
                                                        coordinator.openConversation(conv.id)
                                                        showHistorySheet = false
                                                    }
                                                    .padding(start = if (isSelected) 0.dp else 16.dp, end = 6.dp, top = 12.dp, bottom = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                if (isSelected) {
                                                    Box(
                                                        modifier = Modifier
                                                            .width(2.5.dp)
                                                            .fillMaxHeight()
                                                            .background(ZhixuColors.CinnabarRed)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                }
                                                Column(
                                                    modifier = Modifier.weight(1f),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = conv.title.ifBlank { "新对话" },
                                                        fontSize = 14.5.sp,
                                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                        color = if (isSelected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        Box(
                                                            modifier = Modifier
                                                                .size(5.5.dp)
                                                                .clip(CircleShape)
                                                                .background(dotColor)
                                                        )
                                                        Text(
                                                            text = "${AgentOutputParser.statusName(conv.state)} · ${formatEpochTime(conv.updated)}",
                                                            fontSize = 11.5.sp,
                                                            color = ZhixuColors.InkMuted,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Box(
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(CircleShape)
                                                        .clickable(enabled = canDelete) { deleteConfirmTarget = conv },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    Icon(
                                                        imageVector = Lucide.Trash2,
                                                        contentDescription = "删除对话",
                                                        tint = if (canDelete) ZhixuColors.InkSubtle else ZhixuColors.Hairline,
                                                        modifier = Modifier.size(15.dp)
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

    // Delete Conversation Confirm Dialog
    val delTarget = deleteConfirmTarget
    if (delTarget != null) {
        AlertDialog(
            onDismissRequest = { deleteConfirmTarget = null },
            containerColor = ZhixuColors.PaperBg,
            title = { Text("删除这次对话？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "「${delTarget.title}」的全部消息和任务记录将永久删除。已生成的演示稿件会继续保留在「演示」里。",
                    style = MaterialTheme.typography.bodySmall
                )
            },
            confirmButton = {
                ZhixuPrimaryButton(onClick = {
                    coordinator.deleteConversation(delTarget.conversationId)
                    deleteConfirmTarget = null
                }) {
                    Text("删除对话")
                }
            },
            dismissButton = {
                ZhixuLightButton(onClick = { deleteConfirmTarget = null }) {
                    Text("取消")
                }
            }
        )
    }

    if (showAttachmentSheet) {
        AgentAttachmentSheet(
            state = state,
            repo = repo,
            coordinator = coordinator,
            onDismiss = { showAttachmentSheet = false }
        )
    }

    if (showContextDialog) {
        ContextWindowDialog(
            primary = state.liveContextWindow,
            auxiliary = state.liveAuxContextWindow,
            taskTotalTokens = AgentOutputParser.totalTokens(state.latestTask?.usage),
            onDismiss = { showContextDialog = false }
        )
    }

    val inspectTask = inspectedTurnTask
    if (inspectTask != null) {
        val turnSheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { inspectedTurnTask = null },
            sheetState = turnSheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "本轮产出成果",
                    fontFamily = ZhixuSerif,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkPrimary
                )
                val turnArtifacts = AgentOutputParser.artifacts(inspectTask.output)
                val turnWebSources = AgentOutputParser.webSources(inspectTask.output)
                val turnCsv = AgentOutputParser.hasCsvResult(inspectTask.output)

                ArtifactsSection(
                    artifacts = turnArtifacts,
                    hasCsvResult = turnCsv,
                    csvName = AgentOutputParser.csvResultName(inspectTask.output),
                    baseUrl = baseUrl,
                    busyArtifactId = busyArtifactId,
                    onZoomImage = { name, url ->
                        inspectedTurnTask = null
                        zoomedImageInfo = name to url
                    },
                    onOpenHtml = { file ->
                        scope.launch {
                            busyArtifactId = file.id
                            runCatching { coordinator.downloadArtifactToCache(file, inspectTask.id) }
                                .onSuccess { localFile ->
                                    busyArtifactId = null
                                    inspectedTurnTask = null
                                    onOpenWebPreview(file.name, "", "", localFile.absolutePath)
                                }
                                .onFailure { busyArtifactId = null }
                        }
                    },
                    onDownloadAndOpen = { file ->
                        scope.launch {
                            busyArtifactId = file.id
                            runCatching { coordinator.downloadArtifactToCache(file, inspectTask.id) }
                                .onSuccess { localFile ->
                                    busyArtifactId = null
                                    openOrShareLocalFile(context, localFile, file.name)
                                }
                                .onFailure { busyArtifactId = null }
                        }
                    },
                    onDownloadCsv = {
                        scope.launch {
                            busyArtifactId = "csv_${inspectTask.id}"
                            runCatching { coordinator.downloadCsvMeanResult(inspectTask.id) }
                                .onSuccess { localFile ->
                                    busyArtifactId = null
                                    openOrShareLocalFile(context, localFile, "mean-result.csv")
                                }
                                .onFailure { busyArtifactId = null }
                        }
                    }
                )

                if (turnWebSources.isNotEmpty()) {
                    WebSourcesStripCard(sources = turnWebSources)
                }
            }
        }
    }

    val zoomed = zoomedImageInfo
    if (zoomed != null) {
        Dialog(
            onDismissRequest = { zoomedImageInfo = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.94f))
                    .statusBarsPadding()
                    .navigationBarsPadding()
            ) {
                val zoomState = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 5.0f))
                AsyncImage(
                    model = zoomed.second,
                    contentDescription = zoomed.first,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .zoomable(zoomState)
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = zoomed.first,
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    ZhixuIconButton(
                        icon = Lucide.X,
                        contentDescription = "关闭图片预览",
                        tint = Color.White,
                        onClick = { zoomedImageInfo = null }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyConversationStarter(
    state: AgentUiState,
    onQuickPrompt: (String) -> Unit
) {
    val hasAttachments = state.attachedPapers.isNotEmpty() ||
        state.attachedAnnotations.isNotEmpty() ||
        state.attachedFiles.isNotEmpty()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ZhixuBrandMark(width = 34.dp)
            Text(
                text = if (hasAttachments) "材料已就绪，随时提问" else "今天想研究什么？",
                style = MaterialTheme.typography.headlineMedium,
                color = ZhixuColors.InkPrimary
            )
            Text(
                text = "支持阅读资料库论文与个人批注、分析本地数据表、运行 Python 绘图，或直接起草与调整演示文稿。",
                style = MaterialTheme.typography.bodyMedium,
                color = ZhixuColors.InkMuted
            )
        }

        val quickPrompts = when {
            state.attachedAnnotations.isNotEmpty() -> listOf(
                "解释这段摘录与批注的核心论证逻辑",
                "结合上下文找出这段内容的关键假设与局限"
            )
            state.attachedPapers.isNotEmpty() -> listOf(
                "总结当前选定内容的核心方法与结论",
                "列出这部分里的关键公式并逐项解释含义"
            )
            state.attachedFiles.isNotEmpty() -> listOf(
                "先读取这个文件的内容，总结结构与关键发现",
                "分析数据分布并用图表展示主要规律"
            )
            else -> listOf(
                "梳理一篇论文的核心推导并生成讲解演示",
                "读取我的实验数据并绘制对比分析图表",
                "介绍你能帮我处理哪些科研辅助任务"
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            quickPrompts.forEach { prompt ->
                ZhixuCard(
                    onClick = { onQuickPrompt(prompt) },
                    enabled = state.aiEnabled
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = ZhixuColors.RedWash,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Lucide.Sparkles, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(14.dp))
                            }
                        }
                        Text(
                            text = prompt,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = ZhixuColors.InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Lucide.ChevronRight, contentDescription = null, tint = ZhixuColors.InkSubtle, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryTurnBlock(
    turn: AgentTurnDto,
    isLoadingResults: Boolean,
    canFollowUpUiContext: Boolean,
    webSources: List<AgentWebSourceItem> = emptyList(),
    hasCachedWebSources: Boolean = false,
    onEnsureWebSources: () -> Unit = {},
    onAttachUiContext: (SelectedUiContextChip) -> Unit,
    onViewResults: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        val q = turn.instruction?.trim().orEmpty()
        if (q.isNotEmpty()) {
            UserPromptBubble(q)
        }

        val fallback = when {
            turn.kind == "generate" && turn.draftId != null -> "已生成演示稿件，后续修改沿用这份稿件。"
            turn.kind == "generate" -> "已保存这轮规划。"
            else -> turn.error ?: "这轮记录已保存。"
        }
        val bodyText = turn.summary?.trim().orEmpty().ifEmpty { fallback }
        val statusText = "${AgentOutputParser.statusName(turn.resolvedState)} · ${formatEpochTime(turn.created)}"

        EditorialAssistantTurn(
            statusLine = statusText,
            showCopy = bodyText.isNotBlank(),
            onCopy = { clipboard.setText(AnnotatedString(bodyText)) }
        ) {
            AgentMarkdownContent(
                markdown = bodyText,
                onOpenAgentFile = { onViewResults() }
            )
            val surfaces = remember(turn.a2uiSurfaces) {
                AgentSurfaceAssembler.declarativeSurfaces(turn.a2uiSurfaces)
            }
            val needsTimelineWebSources = remember(surfaces) {
                timelineHasExternalSourceRefs(surfaces)
            }
            val webCountNullable = turn.webSourceCount
            val mayHaveWebSources = webCountNullable == null || webCountNullable > 0
            LaunchedEffect(turn.id, needsTimelineWebSources, hasCachedWebSources, mayHaveWebSources) {
                if (needsTimelineWebSources && !hasCachedWebSources && mayHaveWebSources) {
                    onEnsureWebSources()
                }
            }
            surfaces.forEach { surface ->
                ZhixuDeclarativeSurfaceCard(
                    surface = surface,
                    onSurfaceAction = null,
                    sourceTaskId = turn.id,
                    canFollowUpUiContext = canFollowUpUiContext,
                    onAttachUiContext = onAttachUiContext,
                    webSources = webSources
                )
            }

            val artCount = turn.artifactCount ?: 0
            val webCount = turn.webSourceCount ?: 0
            if (artCount > 0 || webCount > 0 || turn.hasCsvResultBool) {
                ZhixuLightButton(
                    onClick = onViewResults,
                    enabled = !isLoadingResults,
                    softBackground = true,
                    chromeHeight = 32.dp
                ) {
                    if (isLoadingResults) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = ZhixuColors.CinnabarRed)
                    } else {
                        Icon(Lucide.FileText, contentDescription = null, modifier = Modifier.size(13.dp))
                    }
                    val suffix = when {
                        artCount > 0 -> "$artCount 个文件"
                        webCount > 0 -> "$webCount 个网页来源"
                        else -> "CSV 结果表"
                    }
                    Text("查看本轮成果 · $suffix", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun ActiveTaskTurnBlock(
    task: AgentTaskDto,
    effectiveState: String?,
    streamingReply: String,
    draft: site.sangyong.zhixu.data.model.AgentDraftDto?,
    outline: kotlinx.serialization.json.JsonObject?,
    history: AgentHistoryDto,
    baseUrl: String,
    liveSurfaces: Map<String, kotlinx.serialization.json.JsonObject>,
    liveSurfaceStatuses: Map<String, AgentSurfaceStatusItem>,
    isSending: Boolean,
    isCancelling: Boolean,
    isRetrying: Boolean,
    isApplyingHistory: Boolean,
    isPreparingPreview: Boolean,
    busyArtifactId: String?,
    canFollowUpUiContext: Boolean,
    onAttachUiContext: (SelectedUiContextChip) -> Unit,
    onStop: () -> Unit,
    onRetry: () -> Unit,
    onZoomImage: (String, String) -> Unit,
    onOpenHtmlArtifact: (AgentFileDto) -> Unit,
    onDownloadAndOpenArtifact: (AgentFileDto) -> Unit,
    onDownloadCsvResult: () -> Unit,
    onInstantDraftPreview: (String) -> Unit,
    onPdfDraftPreview: (String) -> Unit,
    onUndoRedo: (String) -> Unit,
    onSurfaceAction: (AgentSurfaceAction) -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val resolvedState = effectiveState ?: task.state
    val isRunning = task.state == "running"

    val blocks = remember(task, effectiveState, streamingReply, draft, outline, history, baseUrl, liveSurfaces, liveSurfaceStatuses) {
        AgentSurfaceAssembler.buildBlocks(
            task = task,
            effectiveState = effectiveState,
            streamingReply = streamingReply,
            draft = draft,
            outline = outline,
            history = history,
            baseUrl = baseUrl,
            liveSurfaces = liveSurfaces,
            liveSurfaceStatuses = liveSurfaceStatuses
        )
    }

    val taskWebSources = remember(task.output) {
        AgentOutputParser.webSources(task.output)
    }

    val copyableMarkdown = remember(blocks, isRunning) {
        if (isRunning) ""
        else blocks.filterIsInstance<AgentSurfaceBlock.MarkdownProse>()
            .joinToString("\n\n") { it.markdown }
    }

    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (task.instruction.isNotBlank()) {
            UserPromptBubble(task.instruction.trim())
        }

        val statusLine = "${AgentOutputParser.statusName(resolvedState)} · ${AgentOutputParser.stageLabel(task.stage, task.activity)}"

        EditorialAssistantTurn(
            statusLine = statusLine,
            showCopy = copyableMarkdown.isNotBlank() && !isRunning,
            onCopy = {
                if (copyableMarkdown.isNotBlank()) clipboard.setText(AnnotatedString(copyableMarkdown))
            }
        ) {
            blocks.forEach { block ->
                when (block) {
                    is AgentSurfaceBlock.ExecutionTrace -> {
                        ThinTraceRail(
                            task = block.task,
                            steps = block.steps,
                            isCancelling = isCancelling,
                            onStop = onStop
                        )
                    }

                    is AgentSurfaceBlock.MarkdownProse -> {
                        AgentMarkdownContent(
                            markdown = block.markdown,
                            onOpenAgentFile = { path ->
                                val fileId = extractAgentFileId(path)
                                val matched = fileId?.let { id ->
                                    AgentOutputParser.artifacts(task.output).firstOrNull { it.id == id }
                                }
                                onDownloadAndOpenArtifact(
                                    matched ?: AgentFileDto(
                                        id = fileId ?: path,
                                        name = "result.csv",
                                        url = path
                                    )
                                )
                            }
                        )
                    }

                    is AgentSurfaceBlock.RecoveryNotice -> {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = ZhixuColors.RedWash,
                            border = BorderStroke(0.8.dp, ZhixuColors.NoticeBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(block.message, fontSize = 12.5.sp, color = ZhixuColors.CinnabarRed)
                                block.notice?.takeIf { it.isNotBlank() }?.let { noticeText ->
                                    Text(noticeText, fontSize = 11.5.sp, color = ZhixuColors.InkMuted)
                                }
                                if (block.canRetry) {
                                    ZhixuPrimaryButton(
                                        onClick = onRetry,
                                        enabled = !isRetrying,
                                        chromeHeight = 34.dp
                                    ) {
                                        if (isRetrying) {
                                            CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 2.dp, color = Color.White)
                                            Text("正在恢复…", fontSize = 12.sp)
                                        } else {
                                            Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(13.dp))
                                            Text(block.retryLabel, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    is AgentSurfaceBlock.ArtifactDeck -> {
                        ArtifactsSection(
                            artifacts = block.artifacts,
                            hasCsvResult = block.hasCsvResult,
                            csvName = block.csvName,
                            baseUrl = baseUrl,
                            busyArtifactId = busyArtifactId,
                            onZoomImage = onZoomImage,
                            onOpenHtml = onOpenHtmlArtifact,
                            onDownloadAndOpen = onDownloadAndOpenArtifact,
                            onDownloadCsv = onDownloadCsvResult
                        )
                    }

                    is AgentSurfaceBlock.WebSourcesStrip -> {
                        WebSourcesStripCard(sources = block.sources)
                    }

                    is AgentSurfaceBlock.PresentationDraftSurface -> {
                        PresentationDraftCard(
                            block = block,
                            isBusy = isRunning || isApplyingHistory || isPreparingPreview,
                            onInstantPreview = { onInstantDraftPreview(block.draft.draftId) },
                            onPdfPreview = { onPdfDraftPreview(block.draft.draftId) },
                            onUndoRedo = onUndoRedo
                        )
                    }

                    is AgentSurfaceBlock.DeclarativeSurface -> {
                        ZhixuDeclarativeSurfaceCard(
                            surface = block,
                            onSurfaceAction = onSurfaceAction.takeIf { task.state == "answered" && !isApplyingHistory },
                            isSubmitting = isSending,
                            sourceTaskId = task.id,
                            canFollowUpUiContext = canFollowUpUiContext,
                            onAttachUiContext = onAttachUiContext,
                            webSources = taskWebSources
                        )
                    }

                    is AgentSurfaceBlock.SurfaceSkeleton -> {
                        ZhixuSurfaceSkeletonCard(skeleton = block)
                    }
                }
            }

            if (isRunning && streamingReply.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    ZhixuLivePulseDot(color = ZhixuColors.CinnabarRed, size = 6.dp)
                    Text(
                        text = "正在生成…",
                        fontSize = 12.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
            } else if (isRunning && blocks.none { it is AgentSurfaceBlock.MarkdownProse || it is AgentSurfaceBlock.ExecutionTrace }) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(vertical = 2.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = ZhixuColors.CinnabarRed)
                    Text(
                        text = AgentOutputParser.stageLabel(task.stage, task.activity).ifBlank { "正在组织回答…" },
                        fontSize = 13.5.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun UserPromptBubble(text: String) {
    val clipboard = LocalClipboardManager.current
    val view = LocalView.current
    var copied by remember(text) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1400L)
            copied = false
        }
    }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        val bubbleShape = RoundedCornerShape(18.dp, 6.dp, 18.dp, 18.dp)
        Surface(
            shape = bubbleShape,
            color = ZhixuColors.PanelBg,
            modifier = Modifier
                .widthIn(max = 310.dp)
                .clip(bubbleShape)
                .combinedClickable(
                    onClick = {},
                    onLongClick = {
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        clipboard.setText(AnnotatedString(text))
                        copied = true
                    }
                )
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = ZhixuColors.InkPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
        androidx.compose.animation.AnimatedVisibility(
            visible = copied,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                modifier = Modifier.padding(end = 6.dp)
            ) {
                Icon(Lucide.Check, contentDescription = null, tint = ZhixuColors.LiveGreen, modifier = Modifier.size(11.dp))
                Text("已复制", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = ZhixuColors.LiveGreen)
            }
        }
    }
}

/**
 * Bubble-free editorial assistant turn rendered directly on the warm paper canvas.
 */
@Composable
private fun EditorialAssistantTurn(
    statusLine: String,
    showCopy: Boolean,
    onCopy: () -> Unit,
    content: @Composable () -> Unit
) {
    var copied by remember { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1600L)
            copied = false
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Surface(shape = CircleShape, color = ZhixuColors.RedWash) {
                Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                    Text("知", fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = ZhixuColors.CinnabarRed)
                }
            }
            Text(
                text = statusLine,
                style = MaterialTheme.typography.labelSmall,
                color = ZhixuColors.InkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        content()

        if (showCopy) {
            val copyView = LocalView.current
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        copyView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onCopy()
                        copied = true
                    },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = if (copied) Lucide.Check else Lucide.Copy,
                    contentDescription = if (copied) "已复制" else "复制回答",
                    modifier = Modifier.size(14.dp),
                    tint = if (copied) ZhixuColors.LiveGreen else ZhixuColors.InkMuted
                )
            }
        }
    }
}

/**
 * Quiet left-vertical-rule thinking & tool trace rail (Claude-style).
 */
@Composable
private fun ThinTraceRail(
    task: AgentTaskDto,
    steps: List<AgentStepItem>,
    isCancelling: Boolean,
    onStop: () -> Unit
) {
    val isRunning = task.state == "running"
    var expanded by remember(task.id, isRunning) { mutableStateOf(isRunning) }

    var elapsedSec by remember(task.id, task.activity?.elapsedSeconds, isRunning) {
        mutableIntStateOf(task.activity?.elapsedSeconds ?: 0)
    }
    LaunchedEffect(task.id, isRunning) {
        if (isRunning) {
            while (true) {
                delay(1000L)
                elapsedSec++
            }
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .fillMaxHeight()
                .background(
                    color = if (isRunning) ZhixuColors.CinnabarRed.copy(alpha = 0.72f) else ZhixuColors.Hairline,
                    shape = RoundedCornerShape(2.dp)
                )
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { expanded = !expanded }
                    .padding(vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(7.dp)
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(modifier = Modifier.size(13.dp), strokeWidth = 1.8.dp, color = ZhixuColors.CinnabarRed)
                    } else {
                        val iconTint = if (task.state == "failed") ZhixuColors.CinnabarRed else ZhixuColors.LiveGreen
                        Icon(
                            imageVector = if (task.state == "failed") Lucide.CircleAlert else Lucide.Check,
                            contentDescription = null,
                            modifier = Modifier.size(13.dp),
                            tint = iconTint
                        )
                    }
                    val headerText = if (isRunning) {
                        "${AgentOutputParser.stageLabel(task.stage, task.activity)} · ${formatDurationSec(elapsedSec)}"
                    } else {
                        val doneCount = steps.count { it.state == "done" }
                        if (steps.isNotEmpty()) "思考与工具步骤 · $doneCount / ${steps.size} 完成" else "处理完成"
                    }
                    Text(
                        text = headerText,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = ZhixuColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Icon(
                    imageVector = if (expanded) Lucide.ChevronUp else Lucide.ChevronDown,
                    contentDescription = if (expanded) "收起" else "展开",
                    modifier = Modifier.size(14.dp),
                    tint = ZhixuColors.InkSubtle
                )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (task.activity?.waitingLong == true && isRunning) {
                    Text("模型服务仍在响应，可继续等待或点击停止。", fontSize = 11.5.sp, color = ZhixuColors.PausedAmber)
                }
                if (steps.isEmpty() && isRunning) {
                    Text("正在准备上下文与工具…", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        steps.forEach { step ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(7.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                when (step.state) {
                                    "running" -> CircularProgressIndicator(
                                        modifier = Modifier.padding(top = 2.dp).size(11.dp),
                                        strokeWidth = 1.6.dp,
                                        color = ZhixuColors.CinnabarRed
                                    )
                                    "error", "interrupted" -> Icon(
                                        Lucide.CircleAlert,
                                        contentDescription = null,
                                        tint = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.padding(top = 2.dp).size(11.dp)
                                    )
                                    else -> Icon(
                                        Lucide.Check,
                                        contentDescription = null,
                                        tint = ZhixuColors.LiveGreen,
                                        modifier = Modifier.padding(top = 2.dp).size(11.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = step.label,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ZhixuColors.InkPrimary
                                    )
                                    if (step.detail.isNotBlank()) {
                                        Text(
                                            text = step.detail,
                                            fontSize = 11.sp,
                                            color = ZhixuColors.InkMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                val durText = when {
                                    step.cached -> "已复用"
                                    step.durationSec != null -> "${String.format(Locale.US, "%.1f", step.durationSec)}s"
                                    step.state == "running" -> "进行中"
                                    else -> ""
                                }
                                if (durText.isNotBlank()) {
                                    Text(durText, fontSize = 11.sp, color = ZhixuColors.InkSubtle)
                                }
                            }
                        }
                    }
                }

                if (isRunning) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        ZhixuLightButton(
                            onClick = onStop,
                            enabled = !isCancelling,
                            activeTint = true,
                            chromeHeight = 30.dp
                        ) {
                            Icon(Lucide.Square, contentDescription = null, modifier = Modifier.size(11.dp))
                            Text(if (isCancelling) "正在停止…" else "停止任务", fontSize = 11.5.sp)
                        }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun ArtifactsSection(
    artifacts: List<AgentFileDto>,
    hasCsvResult: Boolean,
    csvName: String?,
    baseUrl: String,
    busyArtifactId: String?,
    onZoomImage: (String, String) -> Unit,
    onOpenHtml: (AgentFileDto) -> Unit,
    onDownloadAndOpen: (AgentFileDto) -> Unit,
    onDownloadCsv: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (hasCsvResult) {
            ZhixuCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(csvName ?: "CSV 均值结果表", style = MaterialTheme.typography.titleSmall)
                        Text("可下载并在表格软件中打开", style = MaterialTheme.typography.labelSmall)
                    }
                    ZhixuLightButton(
                        onClick = onDownloadCsv,
                        enabled = busyArtifactId == null,
                        softBackground = true,
                        chromeHeight = 32.dp
                    ) {
                        Icon(Lucide.Download, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text("下载 CSV", fontSize = 11.5.sp)
                    }
                }
            }
        }

        artifacts.forEach { file ->
            var showPreviewText by remember(file.id) { mutableStateOf(false) }
            val fullImageUrl = if (file.previewUrl.startsWith("http")) file.previewUrl else "$baseUrl${file.previewUrl}"

            ZhixuCard {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 6.dp)) {
                            Text(
                                text = file.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = OfflineCacheManager.formatBytes(file.size),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (file.isHtml) {
                                ZhixuLightButton(
                                    onClick = { onOpenHtml(file) },
                                    enabled = busyArtifactId == null,
                                    activeTint = true,
                                    chromeHeight = 32.dp
                                ) {
                                    Icon(Lucide.ExternalLink, contentDescription = null, modifier = Modifier.size(13.dp))
                                    Text("网页预览", fontSize = 11.5.sp)
                                }
                            }
                            ZhixuLightButton(
                                onClick = { onDownloadAndOpen(file) },
                                enabled = busyArtifactId == null,
                                softBackground = true,
                                chromeHeight = 32.dp
                            ) {
                                if (busyArtifactId == file.id) {
                                    CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 1.8.dp, color = ZhixuColors.CinnabarRed)
                                } else {
                                    Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(13.dp))
                                }
                                Text("打开/分享", fontSize = 11.5.sp)
                            }
                        }
                    }

                    if (file.isImage) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = ZhixuColors.PaperBg,
                            border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(208.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onZoomImage(file.name, fullImageUrl) }
                        ) {
                            AsyncImage(
                                model = fullImageUrl,
                                contentDescription = file.name,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().padding(6.dp)
                            )
                        }
                    }

                    if (!file.preview.isNullOrBlank()) {
                        Text(
                            text = if (showPreviewText) "收起内容预览 ▲" else "展开内容预览 ▼",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZhixuColors.CinnabarRed,
                            modifier = Modifier.clickable { showPreviewText = !showPreviewText }
                        )
                        if (showPreviewText) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZhixuColors.PanelBg.copy(alpha = 0.65f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = file.preview.orEmpty(),
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = ZhixuColors.InkPrimary,
                                    modifier = Modifier.padding(10.dp)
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
private fun WebSourcesStripCard(sources: List<AgentWebSourceItem>) {
    var expanded by remember { mutableStateOf(false) }
    val context = LocalContext.current

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ZhixuColors.PanelBg.copy(alpha = 0.78f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Lucide.Globe, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZhixuColors.InkMuted)
                    Text("已读取网页来源 · ${sources.size} 篇", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkPrimary)
                }
                Icon(
                    imageVector = if (expanded) Lucide.ChevronUp else Lucide.ChevronDown,
                    contentDescription = null,
                    modifier = Modifier.size(15.dp),
                    tint = ZhixuColors.InkMuted
                )
            }

            if (expanded) {
                sources.forEach { src ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ZhixuColors.SheetWhite,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable {
                                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.url))) }
                            }
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(src.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.CinnabarRed, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${src.host} · 已读取 ${src.readCharacters} / ${src.totalCharacters} 字符", style = MaterialTheme.typography.labelSmall)
                            if (src.excerpt.isNotBlank()) {
                                Text(src.excerpt, fontSize = 11.5.sp, color = ZhixuColors.InkMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresentationDraftCard(
    block: AgentSurfaceBlock.PresentationDraftSurface,
    isBusy: Boolean,
    onInstantPreview: () -> Unit,
    onPdfPreview: () -> Unit,
    onUndoRedo: (String) -> Unit
) {
    var showOutline by remember { mutableStateOf(false) }
    val draft = block.draft
    val outlinePages = block.outlinePages
    val history = block.history

    ZhixuCard(highlightBorder = true) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // 16:9 Live Draft Cover Thumbnail
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ZhixuColors.PanelBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Lucide.Presentation,
                    contentDescription = null,
                    tint = ZhixuColors.InkSubtle.copy(alpha = 0.65f),
                    modifier = Modifier.size(30.dp)
                )
                AsyncImage(
                    model = block.coverUrl,
                    contentDescription = draft.title ?: "演示封面",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Surface(
                    shape = CircleShape,
                    color = ZhixuColors.PaperBg.copy(alpha = 0.92f),
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(8.dp)
                ) {
                    Text(
                        text = "共 ${draft.slideCount} 页",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ZhixuColors.InkPrimary,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = draft.title?.ifBlank { null } ?: "已关联演示草稿",
                        fontFamily = ZhixuSerif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text("可在手机即时预览或导出 PDF · 电脑端支持精细排版", style = MaterialTheme.typography.labelSmall)
                }

                if (history.canUndo || history.canRedo) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        ZhixuIconButton(
                            icon = Lucide.Undo2,
                            contentDescription = "撤销最近修改",
                            enabled = history.canUndo && !isBusy,
                            onClick = { onUndoRedo("undo") }
                        )
                        ZhixuIconButton(
                            icon = Lucide.Redo2,
                            contentDescription = "重做修改",
                            enabled = history.canRedo && !isBusy,
                            onClick = { onUndoRedo("redo") }
                        )
                    }
                }
            }

            if (outlinePages.isNotEmpty()) {
                Text(
                    text = if (showOutline) "收起设计提纲 (${outlinePages.size} 页) ▲" else "查看设计提纲 (${outlinePages.size} 页) ▼",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.CinnabarRed,
                    modifier = Modifier.clickable { showOutline = !showOutline }
                )
                if (showOutline) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        outlinePages.forEachIndexed { idx, p ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = ZhixuColors.PanelBg.copy(alpha = 0.7f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("${idx + 1}. ${p.title}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                    if (p.subtitle.isNotBlank()) {
                                        Text(p.subtitle, fontSize = 11.5.sp, color = ZhixuColors.InkMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ZhixuPrimaryButton(
                    onClick = onInstantPreview,
                    enabled = !isBusy,
                    chromeHeight = 38.dp,
                    modifier = Modifier.weight(1f),
                    fillWidth = true
                ) {
                    Icon(Lucide.Play, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("即时预览幻灯片", fontSize = 12.5.sp)
                }

                ZhixuLightButton(
                    onClick = onPdfPreview,
                    enabled = !isBusy,
                    softBackground = true,
                    chromeHeight = 38.dp
                ) {
                    Icon(Lucide.FileText, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("PDF", fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun EditorialComposerDock(
    state: AgentUiState,
    coordinator: AgentSessionCoordinator,
    onOpenAttachments: () -> Unit,
    onToggleWebSearch: () -> Unit,
    onClearUiContext: () -> Unit,
    onTogglePaperScope: (String, Int) -> Unit,
    onRemovePaper: (String) -> Unit,
    onRemoveAnnotation: (String) -> Unit,
    onRemoveFile: (String) -> Unit,
    onClearVisualIntent: () -> Unit,
    onClearResearchLayout: () -> Unit,
    onUpdateComposerText: (String) -> Unit,
    onSend: () -> Unit,
    onCancel: () -> Unit
) {
    val composerText by remember(coordinator) {
        coordinator.uiState.map { it.composerText }.distinctUntilChanged()
    }.collectAsState(initial = coordinator.uiState.value.composerText)
    val dockView = LocalView.current
    val dockFocusManager = LocalFocusManager.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ZhixuColors.PaperBg)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val showWebSearchToggle = state.aiEnabled && state.webSearchAvailable
        if (
            showWebSearchToggle ||
            state.attachedUiContext != null ||
            state.visualIntent != null ||
            state.researchLayout != null ||
            state.attachedPapers.isNotEmpty() ||
            state.attachedAnnotations.isNotEmpty() ||
            state.attachedFiles.isNotEmpty()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showWebSearchToggle) {
                    WebSearchToggleChip(
                        enabled = state.webSearchEnabled,
                        interactive = !state.isSending,
                        onClick = onToggleWebSearch
                    )
                }
                state.attachedUiContext?.let { uiCtx ->
                    AttachedContextChip(
                        icon = Lucide.Sparkles,
                        label = uiCtx.label,
                        onClick = null,
                        onRemove = onClearUiContext
                    )
                }
                if (state.visualIntent == site.sangyong.zhixu.data.model.AGENT_VISUAL_INTENT_FLOWCHART) {
                    AttachedContextChip(
                        icon = Lucide.Sparkles,
                        label = "交互流程图",
                        onClick = null,
                        onRemove = onClearVisualIntent
                    )
                } else {
                    state.researchLayout?.let { layout ->
                        AttachedContextChip(
                            icon = Lucide.Sparkles,
                            label = site.sangyong.zhixu.data.model.researchLayoutDisplayName(layout),
                            onClick = null,
                            onRemove = onClearResearchLayout
                        )
                    }
                }
                state.attachedPapers.forEach { p ->
                    AttachedContextChip(
                        icon = Lucide.BookOpen,
                        label = p.label,
                        onClick = {
                            val fallbackPage = p.selectedPages.firstOrNull() ?: 1
                            onTogglePaperScope(p.paperId, fallbackPage)
                        },
                        onRemove = { onRemovePaper(p.paperId) }
                    )
                }
                state.attachedAnnotations.forEach { a ->
                    AttachedContextChip(
                        icon = Lucide.Sparkles,
                        label = a.label,
                        onClick = null,
                        onRemove = { onRemoveAnnotation(a.annotationId) }
                    )
                }
                state.attachedFiles.forEach { f ->
                    AttachedContextChip(
                        icon = Lucide.Paperclip,
                        label = f.name,
                        onClick = null,
                        onRemove = { onRemoveFile(f.id) }
                    )
                }
            }
        }

        if (!state.aiEnabled) {
            ZhixuCard {
                Text(
                    text = "当前账号尚未开启 AI 助手权限，可查看历史对话或联系管理员授权。",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        } else {
            val isTaskRunning = state.latestTask?.state == "running"
            val pillShape = RoundedCornerShape(24.dp)
            Surface(
                shape = pillShape,
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(
                        elevation = 4.dp,
                        shape = pillShape,
                        ambientColor = ZhixuColors.ShadowAmbient,
                        spotColor = ZhixuColors.ShadowSpot
                    )
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Left attachment '+' circle button with optional count badge
                    val attachedCount = state.attachedPapers.size +
                        state.attachedAnnotations.size +
                        state.attachedFiles.size +
                        (if (state.attachedUiContext != null) 1 else 0)
                    Box(modifier = Modifier.size(40.dp)) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(ZhixuColors.PanelBg)
                                .clickable(enabled = !state.isUploadingFile) { onOpenAttachments() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Lucide.Plus,
                                contentDescription = "添加论文、批注或文件",
                                tint = if (state.isUploadingFile) ZhixuColors.InkSubtle else ZhixuColors.InkPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        if (attachedCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .offset(x = 2.dp, y = (-2).dp)
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(ZhixuColors.CinnabarRed),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (attachedCount > 9) "9+" else "$attachedCount",
                                    fontSize = 9.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    lineHeight = 10.sp
                                )
                            }
                        }
                    }

                    // Borderless multi-line BasicTextField
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (composerText.isEmpty()) {
                            Text(
                                text = when {
                                    isTaskRunning -> "AI 正在处理本轮请求…"
                                    state.thread?.draft != null -> "继续讨论这份演示，或告诉我如何修改…"
                                    else -> "提问、分析材料，或让我生成演示…"
                                },
                                fontSize = 14.5.sp,
                                color = ZhixuColors.InkSubtle,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = composerText,
                            onValueChange = onUpdateComposerText,
                            enabled = !isTaskRunning && !state.isSending,
                            maxLines = 5,
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.5.sp,
                                lineHeight = 20.sp,
                                color = ZhixuColors.InkPrimary
                            ),
                            cursorBrush = SolidColor(ZhixuColors.CinnabarRed),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Right circular Send / Stop button
                    if (isTaskRunning) {
                        val activeStop = !state.isCancelling
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (activeStop) ZhixuColors.CinnabarRed else ZhixuColors.PanelBg)
                                .clickable(enabled = activeStop) {
                                    dockView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    onCancel()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Lucide.Square,
                                contentDescription = "停止",
                                tint = if (activeStop) Color.White else ZhixuColors.InkSubtle,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    } else {
                        val canSend = !state.isSending && composerText.isNotBlank() && state.latestTask?.legacyDisabled != true
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(if (canSend) ZhixuColors.CinnabarRed else ZhixuColors.PanelBg)
                                .clickable(enabled = canSend) {
                                    dockView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    dockFocusManager.clearFocus()
                                    onSend()
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (state.isSending) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(15.dp),
                                    strokeWidth = 2.dp,
                                    color = ZhixuColors.CinnabarRed
                                )
                            } else {
                                Icon(
                                    imageVector = Lucide.ArrowUp,
                                    contentDescription = "发送",
                                    tint = if (canSend) Color.White else ZhixuColors.InkSubtle,
                                    modifier = Modifier.size(17.dp)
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
private fun WebSearchToggleChip(
    enabled: Boolean,
    interactive: Boolean,
    onClick: () -> Unit
) {
    val chipView = LocalView.current
    val tint = if (enabled) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
    Surface(
        shape = CircleShape,
        color = if (enabled) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
        border = BorderStroke(0.7.dp, if (enabled) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(enabled = interactive) {
                chipView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(
                imageVector = Lucide.Globe,
                contentDescription = null,
                modifier = Modifier.size(13.dp),
                tint = tint
            )
            Text(
                text = "联网搜索",
                fontSize = 11.5.sp,
                fontWeight = if (enabled) FontWeight.SemiBold else FontWeight.Medium,
                color = tint,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun AttachedContextChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: (() -> Unit)?,
    onRemove: () -> Unit
) {
    val chipView = LocalView.current
    Surface(
        shape = CircleShape,
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.6.dp, ZhixuColors.Hairline)
    ) {
        Row(
            modifier = Modifier
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(start = 9.dp, end = 7.dp, top = 5.dp, bottom = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(13.dp), tint = ZhixuColors.CinnabarRed)
            Text(
                text = label,
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Medium,
                color = ZhixuColors.InkPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.widthIn(max = 170.dp)
            )
            Icon(
                Lucide.X,
                contentDescription = "移除",
                modifier = Modifier
                    .size(14.dp)
                    .clickable {
                        chipView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onRemove()
                    },
                tint = ZhixuColors.InkMuted
            )
        }
    }
}

@Composable
private fun ContextWindowDialog(
    primary: AgentContextWindowDto?,
    auxiliary: AgentContextWindowDto?,
    taskTotalTokens: Int?,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ZhixuColors.PaperBg,
        title = { Text("主对话上下文用量", style = MaterialTheme.typography.titleMedium) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (primary != null && primary.isValid) {
                    val approx = if (primary.isActual) "" else "约 "
                    Text(
                        text = "已用 ${primary.formattedPercent}（$approx${primary.usedTokens} / ${primary.contextWindowTokens} tokens）",
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary
                    )
                    Text(
                        text = if (primary.isActual) "来源：最近一次主对话请求实测" else "来源：已选材料与历史离线估算",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (!primary.model.isNullOrBlank()) {
                        Text("模型：${primary.model}", style = MaterialTheme.typography.bodySmall)
                    }
                } else {
                    Text("暂无上下文用量记录，发送消息后自动显示。", style = MaterialTheme.typography.bodySmall)
                }

                if (auxiliary != null && auxiliary.isValid) {
                    ZhixuHairline()
                    val approx = if (auxiliary.isActual) "" else "约 "
                    Text(
                        text = "子请求上下文（单独计量）：$approx${auxiliary.usedTokens} / ${auxiliary.contextWindowTokens} tokens",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                if (taskTotalTokens != null && taskTotalTokens > 0) {
                    Text("本轮任务累计消耗：$taskTotalTokens tokens", style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            ZhixuPrimaryButton(onClick = onDismiss) {
                Text("关闭")
            }
        }
    )
}

private fun formatDurationSec(seconds: Int): String {
    val s = seconds.coerceAtLeast(0)
    return if (s >= 60) "${s / 60} 分 ${s % 60} 秒" else "$s 秒"
}

private fun startOfTodayEpochSec(): Double {
    val cal = java.util.Calendar.getInstance()
    cal.set(java.util.Calendar.HOUR_OF_DAY, 0)
    cal.set(java.util.Calendar.MINUTE, 0)
    cal.set(java.util.Calendar.SECOND, 0)
    cal.set(java.util.Calendar.MILLISECOND, 0)
    return cal.timeInMillis / 1000.0
}

private fun formatEpochTime(sec: Double): String {
    if (sec <= 0.0) return ""
    return runCatching {
        val sdf = SimpleDateFormat("MM-dd HH:mm", Locale.CHINA)
        sdf.format(Date((sec * 1000.0).toLong()))
    }.getOrDefault("")
}

private fun openOrShareLocalFile(context: Context, file: File, displayName: String) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val ext = displayName.substringAfterLast('.', "").lowercase()
    val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext) ?: "*/*"
    val viewIntent = Intent(Intent.ACTION_VIEW).apply {
        setDataAndType(uri, mime)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val started = runCatching {
        context.startActivity(Intent.createChooser(viewIntent, "打开成果文件"))
        true
    }.getOrDefault(false)

    if (!started) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, "分享成果文件"))
        }
    }
}
