@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package site.sangyong.zhixu.ios

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.ComposeUIViewController
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Presentation
import com.composables.icons.lucide.Sparkles
import platform.UIKit.UIViewController
import site.sangyong.zhixu.core.platform.rememberPlatformUrlOpener
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.theme.ZhixuTheme
import site.sangyong.zhixu.core.ui.ZhixuBrandMark
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.model.AgentHistoryDto
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.ui.agent.AgentMarkdownContent
import site.sangyong.zhixu.ui.agent.AgentSurfaceAssembler
import site.sangyong.zhixu.ui.agent.AgentSurfaceBlock
import site.sangyong.zhixu.ui.agent.ZhixuDeclarativeSurfaceCard
import site.sangyong.zhixu.ui.agent.ZhixuSurfaceSkeletonCard

/**
 * Embedded Compose Multiplatform ViewController dedicated exclusively to the AI Assistant message stream:
 * renders Markdown, tables, LaTeX fallback, live surface_status skeletons, and all A2UI v1-v4 native cards
 * (interactive forms, charts, flowcharts, sortable data tables, tabs, accordions, timelines).
 *
 * Chrome (Liquid Glass NavigationStack, TabView, history sheet, and floating Liquid Glass composer)
 * is owned natively by SwiftUI on iOS 27.
 */
fun AgentThreadViewController(
    bridge: ZhixuIosBridge,
    onOpenPreview: (title: String, url: String) -> Unit
): UIViewController = ComposeUIViewController {
    val appSettings by bridge.gateway.appSettingsStateFlow.collectAsState()
    val systemDark = isSystemInDarkTheme()
    val darkTheme = when (appSettings.themeMode) {
        AppThemeMode.DARK -> true
        AppThemeMode.LIGHT -> false
        AppThemeMode.SYSTEM -> systemDark
    }
    ZhixuTheme(darkTheme = darkTheme) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = ZhixuColors.PaperBg
        ) {
            EmbeddedAgentThreadContent(
                bridge = bridge,
                onOpenPreview = onOpenPreview
            )
        }
    }
}

@Composable
private fun EmbeddedAgentThreadContent(
    bridge: ZhixuIosBridge,
    onOpenPreview: (title: String, url: String) -> Unit
) {
    val coordinator = bridge.agentCoordinator
    val state by coordinator.uiState.collectAsState()
    val listState = rememberLazyListState()
    val openPlatformUrl = rememberPlatformUrlOpener()
    val baseUrl = bridge.gateway.client.originOf(bridge.gateway.currentBaseUrl)

    val activeTask = state.latestTask
    val thread = state.thread

    LaunchedEffect(activeTask?.id, state.streamingReply.length, state.liveSurfaces.size, state.liveSurfaceStatuses.size) {
        val total = listState.layoutInfo.totalItemsCount
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 148.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.errorMessage?.let { err ->
            item(key = "agent_error_banner") {
                ZhixuCard(
                    backgroundColor = ZhixuColors.RedWash,
                    borderColor = ZhixuColors.RedWashBorder
                ) {
                    Text(
                        text = err,
                        fontSize = 12.5.sp,
                        color = ZhixuColors.CinnabarRed
                    )
                }
            }
        }

        if (thread == null && activeTask == null) {
            item(key = "agent_empty_welcome") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    ZhixuBrandMark(width = 48.dp)
                    Text(
                        text = "知序 AI 研究助手",
                        fontFamily = ZhixuSerif,
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary
                    )
                    Text(
                        text = "支持深度文献问答、联网检索与 A2UI 原生可视化（图表、流程图、对比表、研究时间轴）",
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        color = ZhixuColors.InkMuted,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val quickPrompts = listOf(
                        "用时间轴梳理大语言模型从 Transformer 到多模态代理的演进脉络",
                        "画一张 RAG 检索增强生成的端到端流程图",
                        "对比常见注意力优化方法（FlashAttention / GQA / MLA）"
                    )
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        quickPrompts.forEach { prompt ->
                            ZhixuCard(
                                onClick = {
                                    coordinator.updateComposerText(prompt)
                                    coordinator.sendMessage()
                                }
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Lucide.Sparkles,
                                        contentDescription = null,
                                        tint = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = prompt,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                        color = ZhixuColors.InkPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val turns = thread?.turns.orEmpty()
            val latestId = activeTask?.id
            turns.forEach { turn ->
                if (turn.id == latestId) return@forEach
                val turnInstruction = turn.instruction.orEmpty()
                if (turnInstruction.isNotBlank()) {
                    item(key = "turn_user_${turn.id}") {
                        IosUserBubble(turnInstruction)
                    }
                }
                item(key = "turn_reply_${turn.id}") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        val replyText = turn.summary.orEmpty()
                        if (replyText.isNotBlank()) {
                            AgentMarkdownContent(markdown = replyText)
                        }
                        val surfaces = AgentSurfaceAssembler.declarativeSurfaces(turn.a2uiSurfaces)
                        val sources = state.turnWebSourcesCache[turn.id].orEmpty()
                        surfaces.forEach { surface ->
                            ZhixuDeclarativeSurfaceCard(
                                surface = surface,
                                onSurfaceAction = null,
                                webSources = sources,
                                onOpenUrl = openPlatformUrl
                            )
                        }
                    }
                }
            }

            if (activeTask != null) {
                item(key = "latest_user_${activeTask.id}") {
                    IosUserBubble(activeTask.instruction)
                }
                val effectiveState = thread?.turns?.lastOrNull { it.id == activeTask.id }?.effectiveState
                val blocks = AgentSurfaceAssembler.buildBlocks(
                    task = activeTask,
                    effectiveState = effectiveState,
                    streamingReply = state.streamingReply,
                    draft = thread?.draft,
                    outline = thread?.outline,
                    history = thread?.history ?: AgentHistoryDto(),
                    baseUrl = baseUrl,
                    liveSurfaces = state.liveSurfaces,
                    liveSurfaceStatuses = state.liveSurfaceStatuses
                )
                val webSources = AgentOutputParser.webSources(activeTask.output)
                blocks.forEachIndexed { idx, block ->
                    item(key = "latest_block_${activeTask.id}_$idx") {
                        when (block) {
                            is AgentSurfaceBlock.MarkdownProse -> {
                                AgentMarkdownContent(markdown = block.markdown)
                            }
                            is AgentSurfaceBlock.SurfaceSkeleton -> {
                                ZhixuSurfaceSkeletonCard(skeleton = block)
                            }
                            is AgentSurfaceBlock.DeclarativeSurface -> {
                                ZhixuDeclarativeSurfaceCard(
                                    surface = block,
                                    onSurfaceAction = { action -> coordinator.handleSurfaceAction(action) },
                                    isSubmitting = state.isSending,
                                    sourceTaskId = activeTask.id,
                                    canFollowUpUiContext = state.uiContextAvailable,
                                    onAttachUiContext = { chip -> coordinator.attachUiContext(chip) },
                                    webSources = webSources,
                                    onOpenUrl = openPlatformUrl
                                )
                            }
                            is AgentSurfaceBlock.RecoveryNotice -> {
                                ZhixuCard(
                                    backgroundColor = ZhixuColors.RedWash,
                                    borderColor = ZhixuColors.RedWashBorder
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(block.message, fontSize = 12.5.sp, color = ZhixuColors.CinnabarRed)
                                        if (block.canRetry) {
                                            ZhixuPrimaryButton(
                                                onClick = { coordinator.retryCurrentTask() },
                                                enabled = !state.isRetrying,
                                                chromeHeight = 34.dp
                                            ) {
                                                Text(block.retryLabel)
                                            }
                                        }
                                    }
                                }
                            }
                            is AgentSurfaceBlock.ExecutionTrace -> {
                                val activeStep = block.steps.lastOrNull()
                                if (activeStep != null || activeTask.state == "running") {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = ZhixuColors.PanelBg,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (activeTask.state == "running") {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(12.dp),
                                                    strokeWidth = 1.6.dp,
                                                    color = ZhixuColors.CinnabarRed
                                                )
                                            }
                                            Text(
                                                text = activeStep?.label ?: "正在思考与执行…",
                                                fontSize = 12.sp,
                                                color = ZhixuColors.InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                            is AgentSurfaceBlock.WebSourcesStrip -> {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(
                                        text = "参考来源",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZhixuColors.InkMuted
                                    )
                                    block.sources.take(5).forEach { src ->
                                        val targetUrl = src.url.orEmpty()
                                        Text(
                                            text = "• ${src.title.ifBlank { targetUrl }}",
                                            fontSize = 12.sp,
                                            color = ZhixuColors.CinnabarRed,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.clickable(enabled = targetUrl.isNotBlank()) {
                                                openPlatformUrl(targetUrl)
                                            }
                                        )
                                    }
                                }
                            }
                            is AgentSurfaceBlock.PresentationDraftSurface -> {
                                ZhixuCard(
                                    onClick = {
                                        val previewUrl = "$baseUrl/api/editor/decks/${block.draft.draftId}/preview"
                                        val deckTitle = block.draft.title?.takeIf { it.isNotBlank() } ?: "演示文稿预览"
                                        onOpenPreview(deckTitle, previewUrl)
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = block.draft.title?.takeIf { it.isNotBlank() } ?: "演示文稿草稿",
                                                style = MaterialTheme.typography.titleSmall
                                            )
                                            Text(
                                                text = "${block.draft.slideCount} 页 · 点击预览",
                                                fontSize = 12.sp,
                                                color = ZhixuColors.InkMuted
                                            )
                                        }
                                        Icon(
                                            imageVector = Lucide.Presentation,
                                            contentDescription = null,
                                            tint = ZhixuColors.CinnabarRed
                                        )
                                    }
                                }
                            }
                            is AgentSurfaceBlock.ArtifactDeck -> Unit
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IosUserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ZhixuColors.PanelBg,
            border = BorderStroke(0.6.dp, ZhixuColors.Hairline)
        ) {
            Text(
                text = text,
                fontSize = 14.5.sp,
                lineHeight = 21.sp,
                color = ZhixuColors.InkPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}
