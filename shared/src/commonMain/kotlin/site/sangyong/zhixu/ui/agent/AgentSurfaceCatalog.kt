package site.sangyong.zhixu.ui.agent

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.core.ui.ZhixuStatusPill
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOG
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOGS
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOG_V3
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOG_V4
import site.sangyong.zhixu.data.model.AgentDraftDto
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentHistoryDto
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.model.AgentOutlinePageItem
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentStepItem
import site.sangyong.zhixu.data.model.AgentSurfaceStatusItem
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentUiContextPayload
import site.sangyong.zhixu.data.model.AgentWebSourceItem

/**
 * User interaction payload emitted from a declarative A2UI-aligned surface card.
 */
data class AgentSurfaceAction(
    val surfaceId: String,
    val actionName: String,
    val context: Map<String, String> = emptyMap(),
    val componentId: String = "",
    val actionType: String? = null,
    val values: JsonObject? = null,
    val previewInstruction: String? = null
)

data class A2uiComponentNode(
    val id: String,
    val type: String,
    val props: JsonObject
)

sealed interface AgentSurfaceBlock {
    data class MarkdownProse(val markdown: String) : AgentSurfaceBlock

    data class ExecutionTrace(
        val task: AgentTaskDto,
        val steps: List<AgentStepItem>
    ) : AgentSurfaceBlock

    data class RecoveryNotice(
        val message: String,
        val notice: String?,
        val canRetry: Boolean,
        val retryLabel: String
    ) : AgentSurfaceBlock

    data class ArtifactDeck(
        val artifacts: List<AgentFileDto>,
        val hasCsvResult: Boolean,
        val csvName: String?
    ) : AgentSurfaceBlock

    data class WebSourcesStrip(
        val sources: List<AgentWebSourceItem>
    ) : AgentSurfaceBlock

    data class PresentationDraftSurface(
        val draft: AgentDraftDto,
        val outlinePages: List<AgentOutlinePageItem>,
        val history: AgentHistoryDto,
        val coverUrl: String
    ) : AgentSurfaceBlock

    data class DeclarativeSurface(
        val surfaceId: String,
        val catalogId: String,
        val components: List<A2uiComponentNode>,
        val dataModel: JsonObject
    ) : AgentSurfaceBlock

    data class SurfaceSkeleton(
        val surfaceId: String,
        val componentType: String,
        val state: String,
        val label: String
    ) : AgentSurfaceBlock
}

/**
 * Pure assembler mapping current Zhixu task outputs + future A2UI 1.0 surfaces
 * into a polymorphic block stream for the editorial Agent screen.
 */
object AgentSurfaceAssembler {
    fun buildBlocks(
        task: AgentTaskDto,
        effectiveState: String?,
        streamingReply: String,
        draft: AgentDraftDto?,
        outline: JsonObject?,
        history: AgentHistoryDto,
        baseUrl: String,
        liveSurfaces: Map<String, JsonObject> = emptyMap(),
        liveSurfaceStatuses: Map<String, AgentSurfaceStatusItem> = emptyMap()
    ): List<AgentSurfaceBlock> {
        val blocks = mutableListOf<AgentSurfaceBlock>()
        val resolvedState = effectiveState ?: task.state
        val isRunning = task.state == "running"

        val steps = AgentOutputParser.generalSteps(task.output, task.state, task.inputFiles).ifEmpty {
            AgentOutputParser.v2ToolCalls(task.output)
        }
        if (isRunning || steps.isNotEmpty()) {
            blocks.add(AgentSurfaceBlock.ExecutionTrace(task = task, steps = steps))
        }

        val replyMarkdown = if (task.kind == "chat") {
            streamingReply.ifBlank { AgentOutputParser.replyText(task.output) }.ifBlank {
                when (task.state) {
                    "running" -> ""
                    "cancelled" -> "回答已停止，已收到内容已保留。"
                    else -> "回答未完成，输入已保留。"
                }
            }
        } else {
            val summary = AgentOutputParser.summaryText(task.output)
            val headline = when {
                resolvedState == "undone" -> "这轮修改已撤销，当前展示最新稿件。"
                task.kind == "modify" && task.state == "applied" -> "修改已应用到原稿，可以继续提出修改或撤销。"
                task.kind == "modify" && task.state == "failed" -> "本次修改未完整完成，原稿保持安全状态。"
                task.state == "ready" -> "已生成 ${AgentOutputParser.pageCount(task.output) ?: draft?.slideCount ?: ""} 页可编辑演示文稿。"
                task.state == "failed" -> "任务已暂停，已完成阶段结果已保留。"
                task.state == "cancelled" -> "任务已停止。"
                else -> "正在处理演示任务…"
            }
            if (summary.isNotBlank() && summary != headline) "$headline\n\n$summary" else headline
        }
        if (replyMarkdown.isNotBlank()) {
            blocks.add(AgentSurfaceBlock.MarkdownProse(replyMarkdown))
        }

        val rec = task.recovery
        if (!isRunning && (rec?.action != null || !task.error.isNullOrBlank())) {
            val msg = task.error ?: rec?.reason ?: "任务尚未完成，可继续处理。"
            val canRetry = rec?.allowed == true || (rec == null && !task.legacyDisabled)
            blocks.add(
                AgentSurfaceBlock.RecoveryNotice(
                    message = msg,
                    notice = rec?.notice,
                    canRetry = canRetry,
                    retryLabel = rec?.label ?: "继续重试"
                )
            )
        }

        val artifacts = AgentOutputParser.artifacts(task.output)
        val hasCsv = AgentOutputParser.hasCsvResult(task.output)
        if (artifacts.isNotEmpty() || hasCsv) {
            blocks.add(
                AgentSurfaceBlock.ArtifactDeck(
                    artifacts = artifacts,
                    hasCsvResult = hasCsv,
                    csvName = AgentOutputParser.csvResultName(task.output)
                )
            )
        }

        val webSources = AgentOutputParser.webSources(task.output)
        if (webSources.isNotEmpty()) {
            blocks.add(AgentSurfaceBlock.WebSourcesStrip(webSources))
        }

        if (draft != null && (task.kind != "generate" || task.state == "ready")) {
            val outlinePages = AgentOutputParser.outlinePages(outline).ifEmpty {
                AgentOutputParser.outlinePages(task.output?.get("outline") as? JsonObject)
            }
            val cleanOrigin = baseUrl.trimEnd('/')
            val coverUrl = if (cleanOrigin.isNotEmpty()) {
                "$cleanOrigin/api/studio/items/draft/${draft.draftId}/thumbnail"
            } else {
                "/api/studio/items/draft/${draft.draftId}/thumbnail"
            }
            blocks.add(
                AgentSurfaceBlock.PresentationDraftSurface(
                    draft = draft,
                    outlinePages = outlinePages,
                    history = history,
                    coverUrl = coverUrl
                )
            )
        }

        val surfaces = declarativeSurfaces(
            (task.output?.get("a2ui_surfaces") as? JsonArray).orEmpty(),
            liveSurfaces
        )
        blocks.addAll(surfaces)

        if (isRunning && liveSurfaceStatuses.isNotEmpty()) {
            val renderedIds = surfaces.map { it.surfaceId }.toSet()
            liveSurfaceStatuses.values.forEach { status ->
                if ((status.state == "building" || status.state == "validating") &&
                    status.surfaceId !in renderedIds
                ) {
                    blocks.add(
                        AgentSurfaceBlock.SurfaceSkeleton(
                            surfaceId = status.surfaceId,
                            componentType = status.componentType,
                            state = status.state,
                            label = status.label
                        )
                    )
                }
            }
        }
        return blocks
    }

    fun reduceSurfaceStatus(
        currentStatuses: Map<String, AgentSurfaceStatusItem>,
        liveSurfaces: Map<String, JsonObject>,
        event: AgentSseEvent.SurfaceStatus
    ): Map<String, AgentSurfaceStatusItem> {
        if (event.state == "discarded") {
            return currentStatuses - event.surfaceId
        }
        if (event.state != "building" && event.state != "validating") {
            return currentStatuses
        }
        val existingSurface = liveSurfaces[event.surfaceId]
        if (existingSurface != null) {
            val surfaceEventId = existingSurface["id"]?.jsonPrimitive?.intOrNull ?: Int.MAX_VALUE
            if (event.id <= surfaceEventId) {
                return currentStatuses - event.surfaceId
            }
        }
        val prevId = currentStatuses[event.surfaceId]?.id ?: -1
        if (event.id < prevId) {
            return currentStatuses
        }
        return currentStatuses + (
            event.surfaceId to AgentSurfaceStatusItem(
                id = event.id,
                surfaceId = event.surfaceId,
                componentType = event.componentType.ifBlank { "Card" },
                state = event.state,
                label = event.label
            )
        )
    }

    fun defaultSurfaceStatusLabel(componentType: String, state: String): String {
        val validating = state == "validating"
        return when (componentType) {
            "Timeline" -> if (validating) "正在核对时间轴…" else "正在整理时间轴…"
            "DataTable" -> if (validating) "正在核对对比表…" else "正在整理对比表…"
            "Tabs" -> if (validating) "正在核对分项对比…" else "正在整理分项对比…"
            "Accordion" -> if (validating) "正在核对分步推导…" else "正在整理分步推导…"
            "Flowchart" -> if (validating) "正在核对流程图…" else "正在绘制流程图…"
            "Chart" -> if (validating) "正在核对分析图表…" else "正在生成分析图表…"
            else -> if (validating) "正在核对结构化卡片…" else "正在整理结构化卡片…"
        }
    }

    fun declarativeSurfaces(
        persisted: List<JsonElement>,
        live: Map<String, JsonObject> = emptyMap()
    ): List<AgentSurfaceBlock.DeclarativeSurface> {
        val merged = linkedMapOf<String, JsonObject>()
        persisted.forEachIndexed { index, item ->
            val surface = item as? JsonObject ?: return@forEachIndexed
            val id = surface["surfaceId"]?.jsonPrimitive?.contentOrNull
                ?: surface["surface_id"]?.jsonPrimitive?.contentOrNull
                ?: "output_surface_$index"
            merged[id] = surface
        }
        live.forEach { (id, surface) ->
            val saved = merged[id]
            val savedId = saved?.get("id")?.jsonPrimitive?.intOrNull ?: -1
            val eventId = surface["id"]?.jsonPrimitive?.intOrNull ?: 0
            val savedHasSubmitted = (saved?.get("dataModel") as? JsonObject)?.containsKey("submitted") == true
            val liveHasSubmitted = (surface["dataModel"] as? JsonObject)?.containsKey("submitted") == true
            val shouldPreferSavedSubmitted = saved != null && savedHasSubmitted && !liveHasSubmitted && eventId <= savedId
            if (!shouldPreferSavedSubmitted && eventId >= savedId) {
                merged[id] = surface
            }
        }
        return merged.mapNotNull { (id, surface) -> parseDeclarativeSurface(id, surface) }
    }

    private fun parseDeclarativeSurface(surfaceId: String, obj: JsonObject): AgentSurfaceBlock.DeclarativeSurface? {
        val catalogId = obj["catalogId"]?.jsonPrimitive?.contentOrNull
            ?: obj["catalog_id"]?.jsonPrimitive?.contentOrNull
            ?: AGENT_A2UI_CATALOG
        if (catalogId !in AGENT_A2UI_CATALOGS) return null
        if (catalogId == AGENT_A2UI_CATALOG_V3 && !isStrictSurfaceId(surfaceId)) return null
        val dataModel = (obj["dataModel"] as? JsonObject)
            ?: (obj["data_model"] as? JsonObject)
            ?: JsonObject(emptyMap())
        val rawComponents = obj["components"] as? JsonArray ?: return null
        val nodes = rawComponents.mapIndexedNotNull { idx, el ->
            val compObj = el as? JsonObject ?: return@mapIndexedNotNull null
            val type = compObj["type"]?.jsonPrimitive?.contentOrNull
                ?: compObj["component"]?.jsonPrimitive?.contentOrNull
                ?: return@mapIndexedNotNull null
            val id = compObj["id"]?.jsonPrimitive?.contentOrNull ?: "${surfaceId}_$idx"
            val props = (compObj["props"] as? JsonObject) ?: compObj
            A2uiComponentNode(id = id, type = type, props = props)
        }
        if (nodes.isEmpty()) return null
        if (catalogId == AGENT_A2UI_CATALOG_V3 && !isValidV3FlowchartSurface(surfaceId, nodes)) {
            return null
        }
        if (catalogId == AGENT_A2UI_CATALOG_V4 && validateV4ResearchSnapshot(obj) == null) {
            return null
        }
        return AgentSurfaceBlock.DeclarativeSurface(
            surfaceId = surfaceId,
            catalogId = catalogId,
            components = nodes,
            dataModel = dataModel
        )
    }

    private fun isValidV3FlowchartSurface(
        surfaceId: String,
        nodes: List<A2uiComponentNode>
    ): Boolean {
        val topFlowcharts = nodes.filter { it.type == "Flowchart" }
        if (topFlowcharts.size != 1) return false
        if (parseAndValidateFlowchartSpec(topFlowcharts[0].props) == null) return false

        val seenComponentIds = hashSetOf<String>()
        var totalNodeCount = 0
        fun walk(list: List<A2uiComponentNode>, depth: Int, allowFlowchart: Boolean): Boolean {
            if (depth > 4) return false
            for (n in list) {
                totalNodeCount++
                if (totalNodeCount > 24) return false
                if (!isStrictComponentId(n.id) || !seenComponentIds.add(n.id)) return false
                if (!allowFlowchart && n.type == "Flowchart") return false
                val children = n.props["children"] as? JsonArray ?: continue
                val childNodes = children.mapIndexedNotNull { idx, el ->
                    val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                    val type = obj["type"]?.jsonPrimitive?.contentOrNull
                        ?: obj["component"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapIndexedNotNull null
                    val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${surfaceId}_child_$idx"
                    val props = (obj["props"] as? JsonObject) ?: obj
                    A2uiComponentNode(id = id, type = type, props = props)
                }
                if (!walk(childNodes, depth + 1, allowFlowchart = false)) return false
            }
            return true
        }
        return walk(nodes, depth = 0, allowFlowchart = true)
    }
}

private fun buildChartOrderMap(
    surfaceId: String,
    nodes: List<A2uiComponentNode>
): Map<String, Int> {
    val order = linkedMapOf<String, Int>()
    fun walk(list: List<A2uiComponentNode>, depth: Int) {
        if (depth > 4) return
        list.forEach { n ->
            if (n.type == "Chart" && !order.containsKey(n.id)) {
                order[n.id] = order.size
            }
            val children = n.props["children"] as? JsonArray ?: return@forEach
            val childNodes = children.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val type = obj["type"]?.jsonPrimitive?.contentOrNull
                    ?: obj["component"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapIndexedNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${surfaceId}_child_$idx"
                val props = (obj["props"] as? JsonObject) ?: obj
                A2uiComponentNode(id = id, type = type, props = props)
            }
            if (childNodes.isNotEmpty()) walk(childNodes, depth + 1)
        }
    }
    walk(nodes, 0)
    return order
}

@Composable
fun ZhixuSurfaceSkeletonCard(skeleton: AgentSurfaceBlock.SurfaceSkeleton) {
    val transition = rememberInfiniteTransition(label = "a2ui_surface_skeleton")
    val pulseAlpha by transition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 950),
            repeatMode = RepeatMode.Reverse
        ),
        label = "a2ui_surface_skeleton_alpha"
    )
    val barColor = ZhixuColors.PanelBg.copy(alpha = pulseAlpha)
    val accentBarColor = ZhixuColors.RedWash.copy(alpha = pulseAlpha)
    val hint = skeleton.label.ifBlank {
        AgentSurfaceAssembler.defaultSurfaceStatusLabel(skeleton.componentType, skeleton.state)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 1.8.dp,
                    color = ZhixuColors.CinnabarRed
                )
                Text(
                    text = hint,
                    fontFamily = ZhixuSerif,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                ZhixuStatusPill(
                    label = if (skeleton.state == "validating") "核对中" else "生成中",
                    containerColor = ZhixuColors.RedWash,
                    contentColor = ZhixuColors.CinnabarRed
                )
            }

            when (skeleton.componentType) {
                "Timeline" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf(0.74f, 0.88f, 0.62f).forEachIndexed { idx, widthFraction ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(20.dp)
                                        .clip(CircleShape)
                                        .background(accentBarColor)
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(widthFraction)
                                            .height(12.dp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(barColor)
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth((widthFraction - 0.16f).coerceAtLeast(0.4f))
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(5.dp))
                                            .background(barColor)
                                    )
                                    if (idx < 2) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                "DataTable" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .clip(RoundedCornerShape(7.dp))
                                .background(accentBarColor)
                        )
                        repeat(3) {
                            ZhixuHairline()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .weight(1.3f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(barColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(barColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .weight(0.9f)
                                        .height(12.dp)
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(barColor)
                                )
                            }
                        }
                    }
                }

                "Tabs" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(accentBarColor)
                            )
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(barColor)
                            )
                            Box(
                                modifier = Modifier
                                    .width(68.dp)
                                    .height(26.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(barColor)
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.92f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.76f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                    }
                }

                "Accordion" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(0.88f, 0.72f, 0.8f).forEach { w ->
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(w)
                                    .height(30.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(barColor)
                            )
                        }
                    }
                }

                "Flowchart" -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.62f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(accentBarColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(12.dp)
                                .background(ZhixuColors.Hairline)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.72f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(12.dp)
                                .background(ZhixuColors.Hairline)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.56f)
                                .height(30.dp)
                                .clip(RoundedCornerShape(9.dp))
                                .background(barColor)
                        )
                    }
                }

                "Chart" -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(64.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            listOf(0.55f, 0.92f, 0.7f, 0.42f).forEachIndexed { idx, h ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .height((60 * h).dp)
                                        .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                                        .background(if (idx == 1) accentBarColor else barColor)
                                )
                            }
                        }
                        ZhixuHairline()
                    }
                }

                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.66f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(accentBarColor)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.94f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.74f)
                                .height(12.dp)
                                .clip(RoundedCornerShape(6.dp))
                                .background(barColor)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Lightweight native renderer for ZhixuPaperCatalog A2UI nodes matching Scheme A styling.
 * Unknown nodes are safely skipped without crashing.
 */
@Composable
fun ZhixuDeclarativeSurfaceCard(
    surface: AgentSurfaceBlock.DeclarativeSurface,
    onSurfaceAction: ((AgentSurfaceAction) -> Unit)?,
    isSubmitting: Boolean = false,
    sourceTaskId: String? = null,
    canFollowUpUiContext: Boolean = false,
    onAttachUiContext: ((SelectedUiContextChip) -> Unit)? = null,
    webSources: List<AgentWebSourceItem> = emptyList(),
    onOpenUrl: ((String) -> Unit)? = null
) {
    val formFields = remember(surface) { extractFormFields(surface.components) }
    val submitted = remember(surface.dataModel) { parseSubmittedState(surface.dataModel) }
    val isFormSurface = formFields.isNotEmpty()
    val isFormInteractive = onSurfaceAction != null && submitted == null
    var formDraft by remember(surface.surfaceId, submitted, isFormInteractive) {
        mutableStateOf(initialFormValues(formFields, submitted, isFormInteractive))
    }
    val chartOrderById = remember(surface) { buildChartOrderMap(surface.surfaceId, surface.components) }

    if (surface.catalogId == AGENT_A2UI_CATALOG_V4 && surface.components.size == 1) {
        RenderCatalogNode(
            surfaceId = surface.surfaceId,
            node = surface.components.first(),
            onSurfaceAction = onSurfaceAction,
            isSubmitting = isSubmitting,
            formFields = formFields,
            submitted = submitted,
            isFormInteractive = isFormInteractive,
            formDraft = formDraft,
            onUpdateFormField = { fieldName, value ->
                formDraft = formDraft + (fieldName to value)
            },
            chartOrderById = chartOrderById,
            sourceTaskId = sourceTaskId,
            canFollowUpUiContext = canFollowUpUiContext,
            onAttachUiContext = onAttachUiContext,
            webSources = webSources,
            onOpenUrl = onOpenUrl
        )
        return
    }

    ZhixuCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isFormSurface && !isFormInteractive) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (submitted != null) {
                        ZhixuStatusPill(
                            label = "已提交",
                            containerColor = ZhixuColors.LiveGreenWash,
                            contentColor = ZhixuColors.LiveGreen
                        )
                    } else {
                        ZhixuStatusPill(
                            label = "仅回看",
                            containerColor = ZhixuColors.PanelBg,
                            contentColor = ZhixuColors.InkMuted
                        )
                    }
                }
            }
            surface.components.forEach { node ->
                RenderCatalogNode(
                    surfaceId = surface.surfaceId,
                    node = node,
                    onSurfaceAction = onSurfaceAction,
                    isSubmitting = isSubmitting,
                    formFields = formFields,
                    submitted = submitted,
                    isFormInteractive = isFormInteractive,
                    formDraft = formDraft,
                    onUpdateFormField = { fieldName, value ->
                        formDraft = formDraft + (fieldName to value)
                    },
                    chartOrderById = chartOrderById,
                    sourceTaskId = sourceTaskId,
                    canFollowUpUiContext = canFollowUpUiContext,
                    onAttachUiContext = onAttachUiContext,
                    webSources = webSources,
                    onOpenUrl = onOpenUrl
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenderCatalogNode(
    surfaceId: String,
    node: A2uiComponentNode,
    onSurfaceAction: ((AgentSurfaceAction) -> Unit)?,
    isSubmitting: Boolean = false,
    formFields: List<A2uiFormFieldSpec> = emptyList(),
    submitted: A2uiSubmittedState? = null,
    isFormInteractive: Boolean = false,
    formDraft: Map<String, Any> = emptyMap(),
    onUpdateFormField: (String, Any) -> Unit = { _, _ -> },
    chartOrderById: Map<String, Int> = emptyMap(),
    sourceTaskId: String? = null,
    canFollowUpUiContext: Boolean = false,
    onAttachUiContext: ((SelectedUiContextChip) -> Unit)? = null,
    webSources: List<AgentWebSourceItem> = emptyList(),
    onOpenUrl: ((String) -> Unit)? = null,
    depth: Int = 0
) {
    if (depth > 4) return
    val props = node.props
    when (node.type) {
        "Card" -> {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZhixuColors.PanelBg.copy(alpha = 0.7f),
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RenderChildren(
                        surfaceId, props["children"] as? JsonArray, onSurfaceAction,
                        isSubmitting, formFields, submitted, isFormInteractive, formDraft, onUpdateFormField, chartOrderById,
                        sourceTaskId, canFollowUpUiContext, onAttachUiContext, webSources, onOpenUrl, depth + 1
                    )
                }
            }
        }

        "Column" -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                RenderChildren(
                    surfaceId, props["children"] as? JsonArray, onSurfaceAction,
                    isSubmitting, formFields, submitted, isFormInteractive, formDraft, onUpdateFormField, chartOrderById,
                    sourceTaskId, canFollowUpUiContext, onAttachUiContext, webSources, onOpenUrl, depth + 1
                )
            }
        }

        "Row" -> {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RenderChildren(
                    surfaceId, props["children"] as? JsonArray, onSurfaceAction,
                    isSubmitting, formFields, submitted, isFormInteractive, formDraft, onUpdateFormField, chartOrderById,
                    sourceTaskId, canFollowUpUiContext, onAttachUiContext, webSources, onOpenUrl, depth + 1
                )
            }
        }

        "Text" -> {
            val text = props["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (text.isNotBlank()) {
                when (props["variant"]?.jsonPrimitive?.contentOrNull) {
                    "title" -> Text(
                        text = text,
                        fontFamily = ZhixuSerif,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary
                    )
                    "caption" -> Text(
                        text = text,
                        style = MaterialTheme.typography.bodySmall
                    )
                    else -> Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = ZhixuColors.InkPrimary
                    )
                }
            }
        }

        "Metric" -> {
            val label = props["label"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val value = props["value"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (label.isNotBlank() || value.isNotBlank()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ZhixuColors.PanelBg.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = value,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary,
                        textAlign = TextAlign.End
                    )
                }
            }
        }

        "Badge" -> {
            val label = props["label"]?.jsonPrimitive?.contentOrNull
                ?: props["text"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (label.isNotBlank()) {
                val tone = props["tone"]?.jsonPrimitive?.contentOrNull
                val (bg, fg) = when (tone) {
                    "red", "accent" -> ZhixuColors.RedWash to ZhixuColors.CinnabarRed
                    "green", "success" -> ZhixuColors.LiveGreenWash to ZhixuColors.LiveGreen
                    else -> ZhixuColors.PanelBg to ZhixuColors.InkPrimary
                }
                ZhixuStatusPill(label = label, containerColor = bg, contentColor = fg)
            }
        }

        "CheckboxGroup" -> {
            val spec = parseFormFieldSpec(node) as? A2uiFormFieldSpec.CheckboxGroup ?: return
            val selected = (formDraft[spec.name] as? List<*>)?.filterIsInstance<String>().orEmpty()
            val error = if (isFormInteractive && selected.size < spec.minSelect) "至少选择 ${spec.minSelect} 项" else null
            RenderCheckboxGroupNode(
                spec = spec,
                selectedValues = selected,
                enabled = isFormInteractive && !isSubmitting,
                errorText = error,
                onToggle = { optionValue ->
                    val currentSet = selected.toMutableSet()
                    if (optionValue in currentSet) {
                        currentSet.remove(optionValue)
                    } else if (currentSet.size < spec.maxSelect) {
                        currentSet.add(optionValue)
                    }
                    val ordered = spec.options.map { it.value }.filter { it in currentSet }
                    onUpdateFormField(spec.name, ordered)
                }
            )
        }

        "RadioGroup" -> {
            val spec = parseFormFieldSpec(node) as? A2uiFormFieldSpec.RadioGroup ?: return
            val chosen = (formDraft[spec.name] as? String).orEmpty()
            RenderRadioGroupNode(
                spec = spec,
                selectedValue = chosen,
                enabled = isFormInteractive && !isSubmitting,
                onSelect = { optionValue ->
                    onUpdateFormField(spec.name, optionValue)
                }
            )
        }

        "TextInput" -> {
            val spec = parseFormFieldSpec(node) as? A2uiFormFieldSpec.TextInput ?: return
            val currentVal = (formDraft[spec.name] as? String).orEmpty()
            val error = if (isFormInteractive) {
                validateFormValues(listOf(spec), listOf(spec.name), formDraft).fieldErrors[spec.name]
            } else {
                null
            }
            RenderTextInputNode(
                spec = spec,
                value = currentVal,
                errorText = error,
                enabled = isFormInteractive && !isSubmitting,
                isSubmittedReplay = submitted != null,
                onValueChange = { nextVal ->
                    onUpdateFormField(spec.name, nextVal)
                }
            )
        }

        "Chart" -> {
            val spec = parseChartSpec(props) ?: return
            RenderNativeChartCard(spec = spec, chartIndex = chartOrderById[node.id] ?: 0)
        }

        "Flowchart" -> {
            val spec = parseAndValidateFlowchartSpec(props) ?: return
            val followUpTaskId = sourceTaskId?.takeIf { canFollowUpUiContext && onAttachUiContext != null && it.isNotBlank() }
            RenderNativeFlowchartCard(
                spec = spec,
                canFollowUp = followUpTaskId != null,
                onFollowUpNode = if (followUpTaskId != null && onAttachUiContext != null) {
                    { nodeId, nodeLabel ->
                        onAttachUiContext(
                            SelectedUiContextChip(
                                payload = AgentUiContextPayload.FlowchartNode(
                                    sourceTaskId = followUpTaskId,
                                    surfaceId = surfaceId,
                                    componentId = node.id,
                                    nodeId = nodeId
                                ),
                                label = "节点：$nodeLabel",
                                defaultPrompt = "请展开说明「$nodeLabel」这一步怎么做。"
                            )
                        )
                    }
                } else {
                    null
                }
            )
        }

        "DataTable" -> {
            val spec = parseAndValidateDataTableSpec(props) ?: return
            val followUpTaskId = sourceTaskId?.takeIf { canFollowUpUiContext && onAttachUiContext != null && it.isNotBlank() }
            RenderNativeDataTableCard(
                spec = spec,
                canFollowUp = followUpTaskId != null,
                onFollowUpRows = if (followUpTaskId != null && onAttachUiContext != null) {
                    { rowIds, previewLabel ->
                        onAttachUiContext(
                            SelectedUiContextChip(
                                payload = AgentUiContextPayload.DataTableRows(
                                    sourceTaskId = followUpTaskId,
                                    surfaceId = surfaceId,
                                    componentId = node.id,
                                    rowIds = rowIds
                                ),
                                label = previewLabel,
                                defaultPrompt = "请分析选中的 ${rowIds.size} 行，说明主要差异。"
                            )
                        )
                    }
                } else {
                    null
                }
            )
        }

        "Tabs" -> {
            val spec = parseAndValidateSectionGroupSpec(props, "Tabs") ?: return
            RenderNativeTabsCard(spec = spec)
        }

        "Accordion" -> {
            val spec = parseAndValidateSectionGroupSpec(props, "Accordion") ?: return
            RenderNativeAccordionCard(spec = spec)
        }

        "Timeline" -> {
            val spec = parseAndValidateTimelineSpec(props) ?: return
            RenderNativeTimelineCard(
                spec = spec,
                webSources = webSources,
                onOpenUrl = onOpenUrl
            )
        }

        "Button" -> {
            val label = props["label"]?.jsonPrimitive?.contentOrNull
                ?: props["text"]?.jsonPrimitive?.contentOrNull
                ?: "执行"
            val actionName = props["action"]?.jsonPrimitive?.contentOrNull
                ?: (props["action"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
                ?: node.id
            val isPrimary = props["primary"]?.jsonPrimitive?.booleanOrNull == true

            if (actionName == "user_action") {
                val actionType = props["actionType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val collectFields = (props["collectFields"] as? JsonArray).orEmpty()
                    .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                val validation = validateFormValues(formFields, collectFields, formDraft)
                val canSubmit = isFormInteractive && !isSubmitting && actionType.isNotBlank() && validation.isValid
                val displayLabel = when {
                    submitted != null -> "已提交"
                    isSubmitting -> "正在提交…"
                    else -> label
                }
                val trigger: () -> Unit = {
                    if (canSubmit) {
                        onSurfaceAction?.invoke(
                            AgentSurfaceAction(
                                surfaceId = surfaceId,
                                actionName = "user_action",
                                componentId = node.id,
                                actionType = actionType,
                                values = validation.normalizedValues,
                                previewInstruction = validation.previewInstruction
                            )
                        )
                    }
                }
                if (isPrimary) {
                    ZhixuPrimaryButton(onClick = trigger, enabled = canSubmit, chromeHeight = 38.dp) {
                        Text(displayLabel, fontSize = 13.sp)
                    }
                } else {
                    ZhixuLightButton(
                        onClick = trigger,
                        enabled = canSubmit,
                        softBackground = true,
                        chromeHeight = 36.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(displayLabel, fontSize = 12.5.sp)
                    }
                }
            } else {
                val contextMap = buildMap {
                    (props["context"] as? JsonObject)?.forEach { (k, v) ->
                        (v as? JsonPrimitive)?.contentOrNull?.let { put(k, it) }
                    }
                    put("label", label)
                    props["prompt"]?.jsonPrimitive?.contentOrNull?.let { put("prompt", it) }
                }
                val hasValidAction = actionName != "send_prompt" || !contextMap["prompt"].isNullOrBlank()
                val isEnabled = onSurfaceAction != null && !isSubmitting && hasValidAction
                val trigger: () -> Unit = {
                    onSurfaceAction?.invoke(AgentSurfaceAction(surfaceId = surfaceId, actionName = actionName, context = contextMap))
                }
                if (isPrimary) {
                    ZhixuPrimaryButton(onClick = trigger, enabled = isEnabled, chromeHeight = 36.dp) {
                        Text(label, fontSize = 12.5.sp)
                    }
                } else {
                    ZhixuLightButton(
                        onClick = trigger,
                        enabled = isEnabled,
                        softBackground = true,
                        chromeHeight = 34.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text(label, fontSize = 12.sp)
                    }
                }
            }
        }

        "Divider" -> ZhixuHairline()
    }
}

@Composable
private fun RenderChildren(
    surfaceId: String,
    children: JsonArray?,
    onSurfaceAction: ((AgentSurfaceAction) -> Unit)?,
    isSubmitting: Boolean,
    formFields: List<A2uiFormFieldSpec>,
    submitted: A2uiSubmittedState?,
    isFormInteractive: Boolean,
    formDraft: Map<String, Any>,
    onUpdateFormField: (String, Any) -> Unit,
    chartOrderById: Map<String, Int>,
    sourceTaskId: String?,
    canFollowUpUiContext: Boolean,
    onAttachUiContext: ((SelectedUiContextChip) -> Unit)?,
    webSources: List<AgentWebSourceItem>,
    onOpenUrl: ((String) -> Unit)?,
    depth: Int
) {
    if (depth > 4) return
    children?.forEachIndexed { idx, el ->
        val obj = el as? JsonObject ?: return@forEachIndexed
        val type = obj["type"]?.jsonPrimitive?.contentOrNull
            ?: obj["component"]?.jsonPrimitive?.contentOrNull
            ?: return@forEachIndexed
        val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${surfaceId}_child_$idx"
        val props = (obj["props"] as? JsonObject) ?: obj
        RenderCatalogNode(
            surfaceId = surfaceId,
            node = A2uiComponentNode(id = id, type = type, props = props),
            onSurfaceAction = onSurfaceAction,
            isSubmitting = isSubmitting,
            formFields = formFields,
            submitted = submitted,
            isFormInteractive = isFormInteractive,
            formDraft = formDraft,
            onUpdateFormField = onUpdateFormField,
            chartOrderById = chartOrderById,
            sourceTaskId = sourceTaskId,
            canFollowUpUiContext = canFollowUpUiContext,
            onAttachUiContext = onAttachUiContext,
            webSources = webSources,
            onOpenUrl = onOpenUrl,
            depth = depth
        )
    }
}
