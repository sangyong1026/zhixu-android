package site.sangyong.zhixu.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronRight
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.FileCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.RefreshCw
import com.composables.icons.lucide.Settings
import com.composables.icons.lucide.Sparkles
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuBrandMark
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuHomeSkeleton
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuLivePulseDot
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.core.ui.ZhixuReadingProgressBar
import site.sangyong.zhixu.data.model.PaperDto
import kotlin.math.roundToInt
import site.sangyong.zhixu.ui.agent.AgentBannerReducer
import site.sangyong.zhixu.ui.agent.AgentBannerStatus
import site.sangyong.zhixu.ui.agent.RunningAgentBanner
import site.sangyong.zhixu.ui.common.ZhixuTopScrimFeatherHeight
import site.sangyong.zhixu.ui.common.ZhixuTopScrimHeader

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    runningAgentTask: RunningAgentBanner? = null,
    hasUpdateAvailable: Boolean = false,
    scrollToTopNonce: Int = 0,
    bottomContentPadding: Dp = 0.dp,
    onExpandBottomBar: () -> Unit = {},
    onOpenRunningAgent: (taskId: String) -> Unit = {},
    onDismissAgentBanner: () -> Unit = {},
    onOpenSpeaker: (sid: String) -> Unit,
    onOpenPaper: (PaperDto) -> Unit,
    onOpenLibraryTab: () -> Unit,
    onOpenAccount: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    var selectedSessionIdx by remember { mutableIntStateOf(0) }
    var updateBannerDismissed by remember { mutableStateOf(false) }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce > 0) {
            listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 12
        }.collect { atTop ->
            if (atTop) onExpandBottomBar()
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
        statusBarTop + 62.dp
    }
    val pullRefreshState = rememberPullToRefreshState()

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
                ZhixuHomeSkeleton(modifier = Modifier.fillMaxSize().padding(top = contentTopPadding))
            } else {
                val activeSessions = state.activeSessions
                val hasLiveDemo = activeSessions.isNotEmpty()
                val chosenSession = activeSessions.getOrNull(selectedSessionIdx.coerceIn(0, (activeSessions.size - 1).coerceAtLeast(0)))

                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = contentTopPadding + 10.dp, end = 16.dp, bottom = 16.dp + bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (state.error != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(1.dp, ZhixuColors.NoticeBorder)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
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
                                    ZhixuLightButton(onClick = { viewModel.refresh() }, chromeHeight = 32.dp) {
                                        Icon(Lucide.RefreshCw, contentDescription = null, modifier = Modifier.size(13.dp))
                                        Text("重试", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    // 0a) Dismissible OTA update banner
                    if (hasUpdateAvailable && !updateBannerDismissed) {
                        item(key = "ota_update_banner") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(0.8.dp, ZhixuColors.RedWashBorder),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(onClick = onOpenSettings)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Lucide.Sparkles,
                                        contentDescription = null,
                                        tint = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = "发现新版本，点击前往设置更新",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .clickable { updateBannerDismissed = true },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Lucide.X,
                                            contentDescription = "忽略更新提示",
                                            tint = ZhixuColors.CinnabarRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 0) AI Assistant Status Banner (running / completed / failed / cancelled)
                    if (runningAgentTask != null) {
                        item(key = "agent_banner_${runningAgentTask.taskId}") {
                            var aiElapsed by remember(
                                runningAgentTask.taskId,
                                runningAgentTask.status,
                                runningAgentTask.serverElapsedSec
                            ) {
                                mutableIntStateOf(
                                    if (runningAgentTask.isRunning) {
                                        ((System.currentTimeMillis() - runningAgentTask.startedAtMs) / 1000L)
                                            .toInt()
                                            .coerceAtLeast(runningAgentTask.serverElapsedSec)
                                    } else {
                                        runningAgentTask.serverElapsedSec
                                    }
                                )
                            }
                            LaunchedEffect(runningAgentTask.taskId, runningAgentTask.status) {
                                if (!runningAgentTask.isRunning) return@LaunchedEffect
                                while (true) {
                                    delay(1000L)
                                    aiElapsed++
                                }
                            }

                            val borderTint = when (runningAgentTask.status) {
                                AgentBannerStatus.RUNNING -> ZhixuColors.RedWashBorder
                                AgentBannerStatus.COMPLETED -> ZhixuColors.LiveGreenBorder
                                AgentBannerStatus.FAILED -> ZhixuColors.PausedAmberBorder
                                AgentBannerStatus.CANCELLED -> null
                            }
                            val accentTint = when (runningAgentTask.status) {
                                AgentBannerStatus.RUNNING -> ZhixuColors.CinnabarRed
                                AgentBannerStatus.COMPLETED -> ZhixuColors.LiveGreen
                                AgentBannerStatus.FAILED -> ZhixuColors.PausedAmber
                                AgentBannerStatus.CANCELLED -> ZhixuColors.InkSubtle
                            }
                            val eyebrowColor = when (runningAgentTask.status) {
                                AgentBannerStatus.RUNNING -> ZhixuColors.CinnabarRed
                                AgentBannerStatus.COMPLETED -> ZhixuColors.LiveGreen
                                AgentBannerStatus.FAILED -> ZhixuColors.PausedAmber
                                AgentBannerStatus.CANCELLED -> ZhixuColors.InkMuted
                            }
                            val eyebrowText = when (runningAgentTask.status) {
                                AgentBannerStatus.RUNNING ->
                                    "AI 助手进行中 · ${AgentBannerReducer.formatElapsedText(aiElapsed)}"
                                AgentBannerStatus.COMPLETED ->
                                    if (runningAgentTask.serverElapsedSec > 0) {
                                        "AI 助手已完成 · 耗时 ${AgentBannerReducer.formatElapsedText(runningAgentTask.serverElapsedSec)}"
                                    } else {
                                        "AI 助手已完成"
                                    }
                                AgentBannerStatus.FAILED -> "AI 助手已暂停"
                                AgentBannerStatus.CANCELLED -> "AI 助手已停止"
                            }
                            val subtitleText = if (runningAgentTask.isRunning) {
                                "${runningAgentTask.stageLabel} · 点击查看进度"
                            } else {
                                runningAgentTask.stageLabel
                            }

                            ZhixuCard(
                                highlightBorder = runningAgentTask.isRunning,
                                borderColor = borderTint,
                                onClick = { onOpenRunningAgent(runningAgentTask.taskId) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(IntrinsicSize.Min),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(3.dp)
                                            .fillMaxHeight()
                                            .background(accentTint, RoundedCornerShape(2.dp))
                                    )
                                    when (runningAgentTask.status) {
                                        AgentBannerStatus.RUNNING -> {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                strokeWidth = 2.2.dp,
                                                color = ZhixuColors.CinnabarRed
                                            )
                                        }
                                        AgentBannerStatus.COMPLETED -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(ZhixuColors.LiveGreenWash),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Lucide.Check,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = ZhixuColors.LiveGreen
                                                )
                                            }
                                        }
                                        AgentBannerStatus.FAILED -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(ZhixuColors.PausedAmberWash),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Lucide.CircleAlert,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = ZhixuColors.PausedAmber
                                                )
                                            }
                                        }
                                        AgentBannerStatus.CANCELLED -> {
                                            Box(
                                                modifier = Modifier
                                                    .size(22.dp)
                                                    .clip(CircleShape)
                                                    .background(ZhixuColors.PanelBg),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Lucide.CircleAlert,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(13.dp),
                                                    tint = ZhixuColors.InkMuted
                                                )
                                            }
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            Icon(
                                                imageVector = Lucide.Sparkles,
                                                contentDescription = null,
                                                modifier = Modifier.size(13.dp),
                                                tint = eyebrowColor
                                            )
                                            Text(
                                                text = eyebrowText,
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = eyebrowColor
                                            )
                                        }
                                        Text(
                                            text = runningAgentTask.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = subtitleText,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!runningAgentTask.isRunning) {
                                        Box(
                                            modifier = Modifier
                                                .size(30.dp)
                                                .clip(CircleShape)
                                                .clickable(onClick = onDismissAgentBanner),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Lucide.X,
                                                contentDescription = "关闭提醒",
                                                tint = ZhixuColors.InkMuted,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    Icon(
                                        imageVector = Lucide.ChevronRight,
                                        contentDescription = "查看 AI 任务",
                                        tint = if (runningAgentTask.isCompleted) ZhixuColors.LiveGreen else ZhixuColors.InkMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 1) Live Presentation Card (Pure white shadowed card matching Concept A mockup)
                    if (chosenSession != null) {
                        item {
                            ZhixuCard(
                                highlightBorder = false,
                                onClick = { onOpenSpeaker(chosenSession.id) }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = ZhixuColors.LiveGreenWash
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                if (chosenSession.live) {
                                                    ZhixuLivePulseDot(color = ZhixuColors.LiveGreen, size = 7.dp)
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(7.dp)
                                                            .clip(CircleShape)
                                                            .background(ZhixuColors.LiveGreen)
                                                    )
                                                }
                                                Text(
                                                    "电脑正在演示",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = ZhixuColors.LiveGreen
                                                )
                                            }
                                        }
                                        Text(
                                            text = "第 ${chosenSession.page + 1} / ${chosenSession.total} 页",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZhixuColors.InkMuted
                                        )
                                    }

                                    if (activeSessions.size > 1) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            activeSessions.forEachIndexed { idx, s ->
                                                val sel = idx == selectedSessionIdx
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = if (sel) ZhixuColors.SheetWhite else ZhixuColors.PanelBg,
                                                    border = BorderStroke(1.dp, if (sel) ZhixuColors.CinnabarRed else ZhixuColors.Hairline),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .clickable { selectedSessionIdx = idx }
                                                ) {
                                                    Text(
                                                        text = s.title.ifBlank { "演示 ${idx + 1}" },
                                                        fontSize = 12.sp,
                                                        fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                        color = if (sel) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    Text(
                                        text = chosenSession.title,
                                        fontFamily = ZhixuSerif,
                                        fontSize = 16.5.sp,
                                        lineHeight = 24.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZhixuColors.InkPrimary
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (chosenSession.live) "实时同步已连接" else "会话等待心跳",
                                            fontSize = 12.sp,
                                            color = if (chosenSession.live) ZhixuColors.LiveGreen else ZhixuColors.PausedAmber
                                        )
                                        ZhixuPrimaryButton(onClick = { onOpenSpeaker(chosenSession.id) }) {
                                            Icon(Lucide.Presentation, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Text("查看讲稿", fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // 2) Continue Reading Card (whole card clickable, no redundant CTA row)
                    val topPaper = state.continueReadingPaper
                    if (topPaper != null) {
                        item {
                            val reading = topPaper.paper.reading
                            val page = reading?.page ?: 1
                            ZhixuCard(onClick = { onOpenPaper(topPaper.paper) }) {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (hasLiveDemo) "继续阅读" else "接着上次位置读",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZhixuColors.InkMuted
                                        )
                                        Text(
                                            text = buildString {
                                                append(topPaper.categoryName)
                                                if (topPaper.paper.noteCount > 0) {
                                                    append(" · ${topPaper.paper.noteCount} 条批注")
                                                }
                                            },
                                            fontSize = 12.sp,
                                            color = ZhixuColors.InkMuted
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        PaperThumbnailBox(
                                            thumbnailUrl = state.baseUrl + topPaper.paper.thumbnailUrl,
                                            pages = topPaper.paper.pages
                                        )

                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Text(
                                                text = topPaper.paper.title,
                                                style = MaterialTheme.typography.titleMedium,
                                                lineHeight = 22.sp
                                            )
                                            val progress = (page.toFloat() / topPaper.paper.pages.coerceAtLeast(1)).coerceIn(0f, 1f)
                                            val pct = (progress * 100f).roundToInt()
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(7.dp),
                                                    color = ZhixuColors.PanelBg
                                                ) {
                                                    Text(
                                                        text = "第 $page / ${topPaper.paper.pages} 页",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = ZhixuColors.InkPrimary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                    )
                                                }
                                                Text(
                                                    text = "$pct%",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.CinnabarRed,
                                                    modifier = Modifier.align(Alignment.CenterVertically)
                                                )
                                                if (topPaper.isOffline) {
                                                    Surface(
                                                        shape = RoundedCornerShape(7.dp),
                                                        color = ZhixuColors.LiveGreenWash
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Icon(Lucide.FileCheck, contentDescription = null, tint = ZhixuColors.LiveGreen, modifier = Modifier.size(12.dp))
                                                            Text("已离线", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.LiveGreen)
                                                        }
                                                    }
                                                }
                                            }
                                            ZhixuReadingProgressBar(
                                                progress = progress,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        Icon(
                                            imageVector = Lucide.ChevronRight,
                                            contentDescription = "继续阅读",
                                            tint = ZhixuColors.InkMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 3) Recent Papers List (exclude topPaper to avoid duplication)
                    val otherRecentPapers = state.recentPapers.filterNot { it.paper.id == topPaper?.paper?.id }
                    if (otherRecentPapers.isNotEmpty()) {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "最近资料与离线论文",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = ZhixuColors.InkMuted
                                )
                                Text(
                                    text = "全部文献",
                                    fontSize = 12.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ZhixuColors.CinnabarRed,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(onClick = onOpenLibraryTab)
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }

                        item {
                            val groupShape = RoundedCornerShape(18.dp)
                            Surface(
                                shape = groupShape,
                                color = ZhixuColors.SheetWhite,
                                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                                shadowElevation = 0.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .shadow(
                                        elevation = 2.dp,
                                        shape = groupShape,
                                        ambientColor = ZhixuColors.ShadowAmbient,
                                        spotColor = ZhixuColors.ShadowSpot
                                    )
                            ) {
                                Column {
                                    otherRecentPapers.forEachIndexed { idx, row ->
                                        if (idx > 0) ZhixuHairline(modifier = Modifier.padding(horizontal = 16.dp))
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { onOpenPaper(row.paper) }
                                                .padding(horizontal = 16.dp, vertical = 13.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Text(
                                                    text = row.paper.title,
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    fontSize = 14.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.InkPrimary,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                val p = row.paper.reading?.page ?: 1
                                                Text(
                                                    text = "第 $p / ${row.paper.pages} 页 · ${if (row.isOffline) "已离线" else "在线"}",
                                                    style = MaterialTheme.typography.bodySmall
                                                )
                                                if (row.paper.pages > 1 && row.paper.reading != null) {
                                                    ZhixuReadingProgressBar(
                                                        progress = (p.toFloat() / row.paper.pages).coerceIn(0f, 1f),
                                                        height = 2.5.dp,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(top = 2.dp)
                                                    )
                                                }
                                            }
                                            Icon(Lucide.ChevronRight, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    } else if (state.error == null) {
                        item {
                            ZhixuCard {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text("资料库暂无已打开论文", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "在电脑开启演示后此处会置顶实时讲稿入口；平时也可从微信直接分享 PDF 导入知序。",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Floating Header with Soft Paper-Tinted Gradient Scrim
        ZhixuTopScrimHeader(
            onMeasuredHeightPx = { headerHeightPx = it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 18.dp, end = 12.dp, top = 8.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    ZhixuBrandMark(width = 30.dp)
                    Column {
                        Text("知序", style = MaterialTheme.typography.titleLarge)
                        Text("研究阅读与随身讲稿", style = MaterialTheme.typography.labelSmall)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(contentAlignment = Alignment.TopEnd) {
                        ZhixuIconButton(
                            icon = Lucide.Settings,
                            contentDescription = if (hasUpdateAvailable) "应用设置（有新版本）" else "应用设置",
                            tint = ZhixuColors.InkPrimary,
                            onClick = onOpenSettings
                        )
                        if (hasUpdateAvailable) {
                            Box(
                                modifier = Modifier
                                    .offset(x = (-10).dp, y = 10.dp)
                                    .size(7.5.dp)
                                    .clip(CircleShape)
                                    .background(ZhixuColors.CinnabarRed)
                                    .border(1.2.dp, ZhixuColors.PaperBg, CircleShape)
                            )
                        }
                    }
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.SheetWhite,
                        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .shadow(2.dp, CircleShape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
                            .clip(CircleShape)
                            .clickable(onClick = onOpenAccount)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(if (state.error == null) ZhixuColors.LiveGreen else ZhixuColors.PausedAmber)
                            )
                            Text(
                                text = state.username.ifBlank { "我的账号" },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.widthIn(max = 110.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun PaperThumbnailBox(
    thumbnailUrl: String,
    pages: Int,
    widthDp: Int = 62
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .width(widthDp.dp)
            .aspectRatio(96f / 136f)
            .shadow(1.5.dp, shape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
            .clip(shape)
            .background(Color.White)
            .border(0.6.dp, ZhixuColors.Hairline, shape),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "${pages}P",
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = ZhixuColors.InkSubtle
        )
        val context = LocalContext.current
        val imageRequest = remember(thumbnailUrl, context) {
            ImageRequest.Builder(context)
                .data(thumbnailUrl)
                .precision(Precision.INEXACT)
                .build()
        }
        AsyncImage(
            model = imageRequest,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
    }
}
