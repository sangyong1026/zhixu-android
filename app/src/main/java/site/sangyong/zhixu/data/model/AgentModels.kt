package site.sangyong.zhixu.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlin.math.roundToInt

@Serializable
data class AgentWebSearchCapabilityDto(
    val available: Boolean = false
)

@Serializable
data class AgentA2uiCapabilityDto(
    val catalogs: List<String> = emptyList(),
    val features: List<String> = emptyList()
)

@Serializable
data class AgentCapabilitiesResponse(
    @SerialName("web_search") val webSearch: AgentWebSearchCapabilityDto? = null,
    val a2ui: AgentA2uiCapabilityDto? = null
) {
    val webSearchAvailable: Boolean
        get() = webSearch?.available == true

    val uiContextAvailable: Boolean
        get() = a2ui?.features?.contains("ui_context") == true

    val availableResearchLayouts: List<String>
        get() {
            val features = a2ui?.features.orEmpty()
            return buildList {
                if ("data_table" in features) add(AGENT_RESEARCH_LAYOUT_DATA_TABLE)
                if ("tabs" in features) {
                    add(AGENT_RESEARCH_LAYOUT_TABS)
                    add(AGENT_RESEARCH_LAYOUT_ACCORDION)
                }
                if ("timeline" in features) add(AGENT_RESEARCH_LAYOUT_TIMELINE)
            }
        }
}

@Serializable
data class AgentConversationsResponse(
    val conversations: List<AgentConversationSummary> = emptyList()
)

@Serializable
data class AgentConversationSummary(
    @SerialName("conversation_id") val conversationId: String,
    val id: String,
    val kind: String = "chat",
    val state: String = "answered",
    val updated: Double = 0.0,
    val title: String = "新对话",
    @SerialName("conversation_title") val conversationTitle: String? = null
)

@Serializable
data class AgentDeleteResponse(
    val deleted: Boolean = false,
    @SerialName("conversation_id") val conversationId: String? = null,
    @SerialName("deleted_tasks") val deletedTasks: Int? = null
)

@Serializable
data class AgentFileDto(
    val id: String,
    val name: String,
    val size: Long = 0L,
    @SerialName("task_id") val taskId: String? = null,
    val url: String = "",
    val preview: String? = null,
    val image: JsonObject? = null
) {
    val isImage: Boolean
        get() {
            val lower = name.lowercase()
            return lower.endsWith(".png") || lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".webp")
        }

    val isHtml: Boolean
        get() {
            val lower = name.lowercase()
            return lower.endsWith(".html") || lower.endsWith(".htm")
        }

    val previewUrl: String
        get() = if (isImage) "$url?preview=true" else url
}

@Serializable
data class AgentFilesResponse(
    val files: List<AgentFileDto> = emptyList(),
    @SerialName("total_bytes") val totalBytes: Long = 0L
)

@Serializable
data class AgentContextWindowDto(
    val unit: String = "",
    val scope: String = "",
    val phase: String = "",
    val stage: String = "",
    val model: String? = null,
    @SerialName("context_window_tokens") val contextWindowTokens: Int = 0,
    @SerialName("actual_input_tokens") val actualInputTokens: Int? = null,
    @SerialName("input_tokens_estimate") val inputTokensEstimate: Int? = null,
    @SerialName("output_reserve_tokens") val outputReserveTokens: Int? = null,
    @SerialName("observed_at") val observedAt: Double? = null
) {
    val isValid: Boolean
        get() = unit == "tokens" && contextWindowTokens > 0 && usedTokens >= 0

    val isActual: Boolean
        get() = actualInputTokens != null

    val usedTokens: Int
        get() = actualInputTokens ?: inputTokensEstimate ?: 0

    val ratioPercent: Double
        get() = if (contextWindowTokens > 0) usedTokens.toDouble() / contextWindowTokens * 100.0 else 0.0

    val formattedPercent: String
        get() {
            if (!isValid) return "—"
            val r = ratioPercent
            return when {
                r > 0.0 && r < 0.1 -> "<0.1%"
                r < 10.0 -> "${(r * 10.0).roundToInt() / 10.0}%"
                else -> "${r.roundToInt()}%"
            }
        }
}

@Serializable
data class AgentActivityDto(
    val label: String = "",
    @SerialName("elapsed_seconds") val elapsedSeconds: Int = 0,
    @SerialName("attempt_seconds") val attemptSeconds: Int = 0,
    @SerialName("waiting_long") val waitingLong: Boolean = false,
    @SerialName("channel_id") val channelId: String? = null,
    val sequence: Int = 0,
    val attempt: Int = 0
)

@Serializable
data class AgentRecoveryDto(
    val action: String? = null,
    val allowed: Boolean = false,
    val label: String? = null,
    val reason: String? = null,
    val notice: String? = null,
    @SerialName("check_status") val checkStatus: String? = null
)

@Serializable
data class AgentPaperSelection(
    val id: String,
    val pages: List<Int> = emptyList()
)

@Serializable
data class AgentAnnotationSelection(
    val id: String,
    @SerialName("include_understanding") val includeUnderstanding: Boolean = true
)

@Serializable
data class AgentMaterialSelectionDto(
    val papers: List<AgentPaperSelection> = emptyList(),
    val annotations: List<AgentAnnotationSelection> = emptyList()
)

@Serializable
data class AgentRetryRequest(
    @SerialName("operation_id") val operationId: String
)

@Serializable
data class DeckHistoryRequest(
    val revision: String,
    @SerialName("operation_id") val operationId: String
)

@Serializable
data class DeckPreviewResponse(
    val url: String = "",
    val revision: String = ""
)

@Serializable
data class AgentTurnDto(
    val id: String,
    val kind: String = "chat",
    val state: String = "answered",
    @SerialName("effective_state") val effectiveState: String? = null,
    val stage: String = "done",
    @SerialName("draft_id") val draftId: String? = null,
    @SerialName("base_revision") val baseRevision: String? = null,
    val error: String? = null,
    val created: Double = 0.0,
    val updated: Double = 0.0,
    val instruction: String? = null,
    val summary: String? = null,
    @SerialName("has_csv_result") val hasCsvResult: JsonElement? = null,
    @SerialName("artifact_count") val artifactCount: Int? = null,
    @SerialName("web_source_count") val webSourceCount: Int? = null,
    @SerialName("applied_revision") val appliedRevision: String? = null,
    @SerialName("a2ui_surfaces") val a2uiSurfaces: List<JsonObject> = emptyList()
) {
    val hasCsvResultBool: Boolean
        get() {
            val prim = hasCsvResult as? JsonPrimitive ?: return false
            return prim.booleanOrNull == true || (prim.intOrNull ?: 0) != 0
        }

    val resolvedState: String
        get() = effectiveState ?: state
}

@Serializable
data class AgentDraftDto(
    @SerialName("draft_id") val draftId: String,
    val revision: String = "",
    val title: String? = null,
    val deck: JsonObject? = null
) {
    val slideCount: Int
        get() = deck?.get("slides")?.jsonArray?.size ?: 0

    val firstSlideId: String?
        get() = deck?.get("slides")?.jsonArray?.firstOrNull()
            ?.jsonObject?.get("id")?.jsonPrimitive?.contentOrNull
}

@Serializable
data class AgentHistoryDto(
    @SerialName("can_undo") val canUndo: Boolean = false,
    @SerialName("can_redo") val canRedo: Boolean = false
)

@Serializable
data class AgentTaskMaterialDto(
    @SerialName("paper_id") val paperId: String = "",
    val title: String = "",
    val page: Int = 1,
    val origin: String = "paper",
    @SerialName("annotation_id") val annotationId: String? = null,
    @SerialName("included_understanding") val includedUnderstanding: Boolean = false
)

@Serializable
data class AgentTaskPaperDto(
    val id: String = "",
    val title: String = "",
    val pages: List<Int> = emptyList()
)

@Serializable
data class AgentTaskDto(
    val id: String,
    @SerialName("conversation_id") val conversationId: String = "",
    val kind: String = "chat",
    val state: String = "answered",
    val stage: String = "done",
    @SerialName("draft_id") val draftId: String? = null,
    @SerialName("base_revision") val baseRevision: String? = null,
    val error: String? = null,
    val created: Double = 0.0,
    val updated: Double = 0.0,
    val title: String = "",
    val instruction: String = "",
    @SerialName("scope_pages") val scopePages: List<Int> = emptyList(),
    @SerialName("pipeline_version") val pipelineVersion: String = "",
    @SerialName("legacy_disabled") val legacyDisabled: Boolean = false,
    @SerialName("stream_after") val streamAfter: Int = 0,
    @SerialName("message_entry") val messageEntry: Boolean = false,
    @SerialName("context_window") val contextWindow: AgentContextWindowDto? = null,
    @SerialName("auxiliary_context_window") val auxiliaryContextWindow: AgentContextWindowDto? = null,
    val activity: AgentActivityDto? = null,
    val recovery: AgentRecoveryDto? = null,
    val output: JsonObject? = null,
    val materials: List<AgentTaskMaterialDto> = emptyList(),
    val papers: List<AgentTaskPaperDto> = emptyList(),
    @SerialName("input_files") val inputFiles: List<AgentFileDto> = emptyList(),
    val usage: JsonObject? = null,
    @SerialName("material_selection") val materialSelection: AgentMaterialSelectionDto? = null
)

@Serializable
data class AgentConversationDetailResponse(
    @SerialName("conversation_id") val conversationId: String,
    val title: String? = null,
    val turns: List<AgentTurnDto> = emptyList(),
    @SerialName("latest_task") val latestTask: AgentTaskDto,
    val outline: JsonObject? = null,
    val draft: AgentDraftDto? = null,
    @SerialName("draft_error") val draftError: String? = null,
    val history: AgentHistoryDto = AgentHistoryDto(),
    @SerialName("context_window") val contextWindow: AgentContextWindowDto? = null,
    @SerialName("auxiliary_context_window") val auxiliaryContextWindow: AgentContextWindowDto? = null,
    @SerialName("material_selection") val materialSelection: AgentMaterialSelectionDto? = null
)

data class AgentStepItem(
    val id: String,
    val tool: String,
    val label: String,
    val state: String,
    val detail: String = "",
    val message: String? = null,
    val durationSec: Double? = null,
    val startedAtEpoch: Double? = null,
    val cached: Boolean = false
)

data class AgentWebSourceItem(
    val id: String,
    val url: String,
    val title: String,
    val readCharacters: Int,
    val totalCharacters: Int,
    val partial: Boolean,
    val reused: Boolean,
    val excerpt: String,
    val retrievedAt: Double
) {
    val host: String
        get() = runCatching { java.net.URI(url).host ?: url }.getOrDefault(url)
}

data class AgentOutlinePageItem(
    val title: String,
    val subtitle: String,
    val intent: String
)

data class AgentSurfaceStatusItem(
    val id: Int,
    val surfaceId: String,
    val componentType: String,
    val state: String,
    val label: String = ""
)

sealed interface AgentSseEvent {
    val numericEventId: Int?
        get() = when (this) {
            is Delta -> id
            is Reset -> id
            is Status -> id
            is ToolResult -> id
            is Done -> id
            is SurfaceUpdate -> id
            is SurfaceStatus -> id
            is Context, is Complete -> null
        }

    data class Delta(val id: Int, val text: String) : AgentSseEvent
    data class Reset(val id: Int) : AgentSseEvent
    data class Status(val id: Int, val action: String, val state: String, val label: String) : AgentSseEvent
    data class ToolResult(val id: Int, val tool: String, val failed: Boolean) : AgentSseEvent
    data class Done(val id: Int, val state: String) : AgentSseEvent
    data class Context(
        val contextWindow: AgentContextWindowDto?,
        val auxiliaryContextWindow: AgentContextWindowDto?
    ) : AgentSseEvent
    data class SurfaceUpdate(
        val id: Int,
        val surfaceId: String,
        val op: String,
        val payload: JsonObject
    ) : AgentSseEvent
    data class SurfaceStatus(
        val id: Int,
        val surfaceId: String,
        val componentType: String,
        val state: String,
        val label: String
    ) : AgentSseEvent
    data class Complete(val state: String) : AgentSseEvent
}

const val AGENT_A2UI_CATALOG = "zhixu.paper.v1"
const val AGENT_A2UI_CATALOG_V2 = "zhixu.paper.v2"
const val AGENT_A2UI_CATALOG_V3 = "zhixu.paper.v3"
const val AGENT_A2UI_CATALOG_V4 = "zhixu.paper.v4"
const val AGENT_VISUAL_INTENT_FLOWCHART = "flowchart"
const val AGENT_RESEARCH_LAYOUT_DATA_TABLE = "data_table"
const val AGENT_RESEARCH_LAYOUT_TABS = "tabs"
const val AGENT_RESEARCH_LAYOUT_ACCORDION = "accordion"
const val AGENT_RESEARCH_LAYOUT_TIMELINE = "timeline"

fun researchLayoutDisplayName(layout: String): String = when (layout) {
    AGENT_RESEARCH_LAYOUT_DATA_TABLE -> "对比表格"
    AGENT_RESEARCH_LAYOUT_TABS -> "页签对比"
    AGENT_RESEARCH_LAYOUT_ACCORDION -> "折叠推导"
    AGENT_RESEARCH_LAYOUT_TIMELINE -> "时间轴"
    else -> layout
}

val AGENT_A2UI_CATALOGS = listOf(AGENT_A2UI_CATALOG, AGENT_A2UI_CATALOG_V2, AGENT_A2UI_CATALOG_V3, AGENT_A2UI_CATALOG_V4)
val AGENT_A2UI_FEATURES = listOf("multi_select_form", "typed_actions", "charts", "flowchart", "data_table", "tabs", "timeline", "ui_context")

data class AgentUserActionPayload(
    val surfaceId: String,
    val sourceTaskId: String,
    val componentId: String,
    val action: String,
    val values: JsonObject
)

sealed interface AgentUiContextPayload {
    val sourceTaskId: String
    val surfaceId: String
    val componentId: String

    data class DataTableRows(
        override val sourceTaskId: String,
        override val surfaceId: String,
        override val componentId: String,
        val rowIds: List<String>
    ) : AgentUiContextPayload

    data class FlowchartNode(
        override val sourceTaskId: String,
        override val surfaceId: String,
        override val componentId: String,
        val nodeId: String
    ) : AgentUiContextPayload
}

object AgentUiContextValidator {
    private val TASK_ID_REGEX = Regex("\\A[a-f0-9]{32}\\z")
    private val SURFACE_ID_REGEX = Regex("\\A[A-Za-z0-9_-]{1,96}\\z")
    private val COMPONENT_ID_REGEX = Regex("\\A[A-Za-z0-9_-]{1,64}\\z")
    private val KEY_REGEX = Regex("\\A[A-Za-z0-9_-]{1,32}\\z")
    private val FORBIDDEN_KEYS = setOf("__proto__", "constructor", "prototype")
    private val DATA_TABLE_KEYS = setOf("source_task_id", "surface_id", "component_id", "kind", "row_ids")
    private val FLOWCHART_KEYS = setOf("source_task_id", "surface_id", "component_id", "kind", "node_id")

    private fun containsControlChars(value: String): Boolean {
        var i = 0
        while (i < value.length) {
            val cp = value.codePointAt(i)
            if (cp in 0x00..0x1F || cp in 0x7F..0x9F || cp == 0x2028 || cp == 0x2029 || cp in 0xD800..0xDFFF) {
                return true
            }
            i += Character.charCount(cp)
        }
        return false
    }

    private fun isValidTaskId(value: String): Boolean = !containsControlChars(value) && TASK_ID_REGEX.matches(value)
    private fun isValidSurfaceId(value: String): Boolean = !containsControlChars(value) && SURFACE_ID_REGEX.matches(value)
    private fun isValidComponentId(value: String): Boolean = !containsControlChars(value) && COMPONENT_ID_REGEX.matches(value)
    private fun isValidRowId(value: String): Boolean = !containsControlChars(value) && KEY_REGEX.matches(value) && value !in FORBIDDEN_KEYS
    private fun isValidNodeId(value: String): Boolean = !containsControlChars(value) && KEY_REGEX.matches(value)

    fun isValid(payload: AgentUiContextPayload): Boolean {
        if (!isValidTaskId(payload.sourceTaskId) ||
            !isValidSurfaceId(payload.surfaceId) ||
            !isValidComponentId(payload.componentId)
        ) {
            return false
        }
        return when (payload) {
            is AgentUiContextPayload.DataTableRows -> {
                payload.rowIds.size in 1..5 &&
                    payload.rowIds.distinct().size == payload.rowIds.size &&
                    payload.rowIds.all(::isValidRowId)
            }
            is AgentUiContextPayload.FlowchartNode -> isValidNodeId(payload.nodeId)
        }
    }

    fun toJson(payload: AgentUiContextPayload): JsonObject = buildJsonObject {
        put("source_task_id", payload.sourceTaskId)
        put("surface_id", payload.surfaceId)
        put("component_id", payload.componentId)
        when (payload) {
            is AgentUiContextPayload.DataTableRows -> {
                put("kind", "data_table")
                putJsonArray("row_ids") { payload.rowIds.forEach { add(JsonPrimitive(it)) } }
            }
            is AgentUiContextPayload.FlowchartNode -> {
                put("kind", "flowchart")
                put("node_id", payload.nodeId)
            }
        }
    }

    fun validateJson(obj: JsonObject): Boolean {
        val kindPrim = obj["kind"] as? JsonPrimitive ?: return false
        if (!kindPrim.isString) return false
        val kind = kindPrim.content
        val expectedKeys = when (kind) {
            "data_table" -> DATA_TABLE_KEYS
            "flowchart" -> FLOWCHART_KEYS
            else -> return false
        }
        if (obj.keys != expectedKeys) return false
        val taskId = (obj["source_task_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return false
        val surfaceId = (obj["surface_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return false
        val componentId = (obj["component_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return false
        if (!isValidTaskId(taskId) || !isValidSurfaceId(surfaceId) || !isValidComponentId(componentId)) return false

        return when (kind) {
            "data_table" -> {
                val arr = obj["row_ids"] as? JsonArray ?: return false
                if (arr.size !in 1..5) return false
                val ids = arr.map { el ->
                    val prim = el as? JsonPrimitive ?: return false
                    if (!prim.isString) return false
                    prim.content
                }
                ids.distinct().size == ids.size && ids.all(::isValidRowId)
            }
            "flowchart" -> {
                val nodeId = (obj["node_id"] as? JsonPrimitive)?.takeIf { it.isString }?.content ?: return false
                isValidNodeId(nodeId)
            }
            else -> false
        }
    }
}

object AgentMessagePayloadBuilder {
    fun build(
        instruction: String,
        operationId: String,
        conversationId: String?,
        papers: List<AgentPaperSelection>,
        annotations: List<AgentAnnotationSelection>,
        fileIds: List<String>,
        draftRevision: String?,
        slideId: String?,
        userAction: AgentUserActionPayload? = null,
        visualIntent: String? = null,
        researchLayout: String? = null,
        webSearch: Boolean = false,
        uiContext: AgentUiContextPayload? = null
    ): JsonObject = buildJsonObject {
        put("operation_id", operationId)
        put("client_capabilities", buildJsonObject {
            putJsonArray("catalogs") { AGENT_A2UI_CATALOGS.forEach { add(JsonPrimitive(it)) } }
            putJsonArray("features") { AGENT_A2UI_FEATURES.forEach { add(JsonPrimitive(it)) } }
        })
        if (!conversationId.isNullOrBlank()) {
            put("conversation_id", conversationId)
        }
        if (userAction != null) {
            if (instruction.isNotBlank()) {
                put("instruction", instruction)
            }
            put("user_action", buildJsonObject {
                put("surface_id", userAction.surfaceId)
                put("source_task_id", userAction.sourceTaskId)
                put("component_id", userAction.componentId)
                put("action", userAction.action)
                put("values", userAction.values)
            })
        } else {
            put("instruction", instruction)
            if (!visualIntent.isNullOrBlank()) {
                put("visual_intent", visualIntent)
            } else if (!researchLayout.isNullOrBlank()) {
                put("research_layout", researchLayout)
            }
            if (webSearch) {
                put("web_search", true)
            }
            if (uiContext != null && !conversationId.isNullOrBlank() && AgentUiContextValidator.isValid(uiContext)) {
                put("ui_context", AgentUiContextValidator.toJson(uiContext))
            }
            putJsonArray("papers") {
                papers.forEach { p ->
                    add(buildJsonObject {
                        put("id", p.id)
                        putJsonArray("pages") { p.pages.forEach { add(JsonPrimitive(it)) } }
                    })
                }
            }
            putJsonArray("annotations") {
                annotations.forEach { a ->
                    add(buildJsonObject {
                        put("id", a.id)
                        put("include_understanding", a.includeUnderstanding)
                    })
                }
            }
            putJsonArray("file_ids") {
                fileIds.forEach { add(JsonPrimitive(it)) }
            }
        }
        if (!draftRevision.isNullOrBlank()) {
            put("revision", draftRevision)
        }
        if (!slideId.isNullOrBlank()) {
            put("slide_id", slideId)
        }
    }
}

object AgentOutputParser {
    private val toolLabels = mapOf(
        "read_slide" to "查看页面",
        "observe_asset" to "查看原图",
        "review_deck" to "检查整稿",
        "layout_diagram" to "编排关系图",
        "edit_text" to "改写文字",
        "style_elements" to "调整样式",
        "read_source" to "阅读原文",
        "read_deck_summary" to "查看稿件结构",
        "resolve_targets" to "定位元素",
        "list_assets" to "查看素材",
        "create_slide" to "设计页面",
        "redesign_slide" to "重做页面",
        "edit_elements" to "调整元素",
        "insert_elements" to "添加元素",
        "delete_elements" to "删除元素",
        "set_theme" to "设计主题",
        "set_notes" to "整理讲稿",
        "reorder_slides" to "调整顺序",
        "check_layout" to "检查排版",
        "render_preview" to "渲染预览",
        "tool_help" to "查看工具说明",
        "finish" to "保存稿件",
        "read_file" to "读取文件",
        "read_url" to "阅读网页",
        "reuse_web" to "复用网页摘录",
        "web_search" to "联网搜索",
        "python" to "Python 分析"
    )

    private val stageLabels = mapOf(
        "routing" to "正在理解需求",
        "reading_files" to "正在读取文件",
        "reading_web" to "正在阅读网页",
        "searching_web" to "正在联网搜索",
        "executing_python" to "正在执行分析",
        "extracting" to "提取论文",
        "reading" to "阅读材料",
        "figures" to "准备原图",
        "planning" to "设计讲述与风格",
        "outline" to "设计讲述与风格",
        "designing" to "设计演示页面",
        "rendering" to "渲染页面",
        "reviewing" to "检查视觉效果",
        "modify" to "修改稿件",
        "cancelling" to "正在停止",
        "done" to "已完成",
        "cancelled" to "已停止"
    )

    fun statusName(state: String): String = when (state) {
        "answered" -> "已回复"
        "running" -> "正在处理"
        "outline_ready" -> "待确认提纲"
        "ready" -> "稿件已生成"
        "failed" -> "已暂停"
        "proposal_ready" -> "待应用修改"
        "applied" -> "修改已应用"
        "discarded" -> "已放弃建议"
        "undone" -> "修改已撤销"
        "cancelled" -> "已停止"
        else -> state
    }

    fun stageLabel(stage: String, activity: AgentActivityDto? = null): String {
        if (stage == "cancelling") return "正在停止"
        if (activity != null && activity.label.isNotBlank()) return activity.label
        return stageLabels[stage] ?: toolLabels[stage] ?: "正在处理"
    }

    fun replyText(output: JsonObject?): String =
        output?.get("reply")?.jsonPrimitive?.contentOrNull.orEmpty()

    fun summaryText(output: JsonObject?): String =
        output?.get("summary")?.jsonPrimitive?.contentOrNull.orEmpty()

    fun routeAction(output: JsonObject?): String? =
        (output?.get("route") as? JsonObject)?.get("action")?.jsonPrimitive?.contentOrNull

    fun pageCount(output: JsonObject?): Int? =
        output?.get("page_count")?.jsonPrimitive?.intOrNull

    fun totalTokens(usage: JsonObject?): Int? =
        usage?.get("total_tokens")?.jsonPrimitive?.intOrNull

    fun progress(output: JsonObject?): Pair<Int, Int>? {
        val obj = output?.get("progress") as? JsonObject ?: return null
        val completed = obj["completed"]?.jsonPrimitive?.intOrNull ?: return null
        val total = obj["total"]?.jsonPrimitive?.intOrNull ?: return null
        return completed to total
    }

    fun hasCsvResult(output: JsonObject?): Boolean =
        output?.containsKey("csv_result") == true && output["csv_result"] is JsonObject

    fun csvResultName(output: JsonObject?): String? =
        (output?.get("csv_result") as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull

    fun artifacts(output: JsonObject?): List<AgentFileDto> {
        val arr = output?.get("artifacts") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val name = obj["name"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            AgentFileDto(
                id = id,
                name = name,
                size = obj["size"]?.jsonPrimitive?.longOrNull ?: 0L,
                taskId = obj["task_id"]?.jsonPrimitive?.contentOrNull,
                url = obj["url"]?.jsonPrimitive?.contentOrNull ?: "/api/agent/files/$id",
                preview = obj["preview"]?.jsonPrimitive?.contentOrNull,
                image = obj["image"] as? JsonObject
            )
        }
    }

    fun webSources(output: JsonObject?): List<AgentWebSourceItem> {
        val arr = output?.get("web_sources") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            if (!url.startsWith("http://") && !url.startsWith("https://")) return@mapNotNull null
            AgentWebSourceItem(
                id = obj["id"]?.jsonPrimitive?.contentOrNull ?: url,
                url = url,
                title = obj["title"]?.jsonPrimitive?.contentOrNull?.ifBlank { url } ?: url,
                readCharacters = obj["read_characters"]?.jsonPrimitive?.intOrNull ?: 0,
                totalCharacters = obj["total_characters"]?.jsonPrimitive?.intOrNull ?: 0,
                partial = obj["partial"]?.jsonPrimitive?.booleanOrNull ?: false,
                reused = obj["reused"]?.jsonPrimitive?.booleanOrNull ?: false,
                excerpt = obj["excerpt"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                retrievedAt = obj["retrieved_at"]?.jsonPrimitive?.doubleOrNull ?: 0.0
            )
        }
    }

    fun generalSteps(output: JsonObject?, taskState: String, inputFiles: List<AgentFileDto>): List<AgentStepItem> {
        val arr = output?.get("general_steps") as? JsonArray ?: return emptyList()
        val fileMap = inputFiles.associateBy { it.id }
        return arr.mapIndexedNotNull { idx, el ->
            val obj = el as? JsonObject ?: return@mapIndexedNotNull null
            val tool = obj["tool"]?.jsonPrimitive?.contentOrNull ?: "python"
            val rawState = obj["state"]?.jsonPrimitive?.contentOrNull
            val hasErr = obj["error"]?.jsonPrimitive?.booleanOrNull == true
            val resolvedState = when {
                rawState == "running" && taskState != "running" -> "interrupted"
                !rawState.isNullOrBlank() -> rawState
                hasErr -> "error"
                else -> "done"
            }
            val fileId = obj["file_id"]?.jsonPrimitive?.contentOrNull
            val sourceLabel = obj["source_title"]?.jsonPrimitive?.contentOrNull
                ?: obj["source_url"]?.jsonPrimitive?.contentOrNull
                ?: obj["file_name"]?.jsonPrimitive?.contentOrNull
                ?: fileId?.let { fileMap[it]?.name }
            val nextStart = obj["next_start"]?.jsonPrimitive?.intOrNull
            val start = obj["start"]?.jsonPrimitive?.intOrNull
            val totalChars = obj["total_characters"]?.jsonPrimitive?.intOrNull
            val end = obj["end"]?.jsonPrimitive?.intOrNull
            val readInfo = when {
                tool == "reuse_web" && end != null -> "历史摘录第 ${(start ?: 0) + 1} 至 $end 字符"
                (tool == "read_file" || tool == "read_url") && totalChars != null -> when {
                    nextStart != null -> "已读取至第 $nextStart / $totalChars 字符"
                    (start ?: 0) > 0 -> "已读取至文件末尾"
                    else -> "已读取全部提取文字"
                }
                else -> null
            }
            val outNames = (obj["output_names"] as? JsonArray)
                ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                .orEmpty()
                .takeIf { it.isNotEmpty() }
                ?.let { "生成：${it.joinToString("、")}" }
            val detail = listOfNotNull(sourceLabel, readInfo, outNames).joinToString(" · ")
            AgentStepItem(
                id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "step_$idx",
                tool = tool,
                label = obj["label"]?.jsonPrimitive?.contentOrNull ?: toolLabels[tool] ?: tool,
                state = resolvedState,
                detail = detail,
                message = obj["message"]?.jsonPrimitive?.contentOrNull,
                durationSec = obj["duration"]?.jsonPrimitive?.doubleOrNull,
                startedAtEpoch = obj["started_at"]?.jsonPrimitive?.doubleOrNull,
                cached = obj["cached"]?.jsonPrimitive?.booleanOrNull == true
            )
        }
    }

    fun v2ToolCalls(output: JsonObject?): List<AgentStepItem> {
        val arr = output?.get("events") as? JsonArray ?: return emptyList()
        val calls = mutableListOf<AgentStepItem>()
        for ((idx, el) in arr.withIndex()) {
            val obj = el as? JsonObject ?: continue
            val tool = obj["tool"]?.jsonPrimitive?.contentOrNull ?: continue
            val state = obj["state"]?.jsonPrimitive?.contentOrNull ?: "done"
            val label = obj["label"]?.jsonPrimitive?.contentOrNull ?: toolLabels[tool] ?: tool
            val detail = obj["detail"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val message = obj["message"]?.jsonPrimitive?.contentOrNull
            val timeSec = obj["time"]?.jsonPrimitive?.doubleOrNull
            val pendingIdx = if (state != "running") {
                calls.indexOfLast { it.tool == tool && it.state == "running" }
            } else -1
            if (pendingIdx >= 0) {
                val startItem = calls[pendingIdx]
                val duration = if (timeSec != null && startItem.startedAtEpoch != null) {
                    (timeSec - startItem.startedAtEpoch).coerceAtLeast(0.0)
                } else null
                calls[pendingIdx] = AgentStepItem(
                    id = startItem.id,
                    tool = tool,
                    label = label,
                    state = state,
                    detail = detail.ifBlank { startItem.detail },
                    message = message ?: startItem.message,
                    durationSec = duration,
                    startedAtEpoch = startItem.startedAtEpoch,
                    cached = obj["cached"]?.jsonPrimitive?.booleanOrNull == true
                )
            } else {
                calls.add(
                    AgentStepItem(
                        id = "v2_$idx",
                        tool = tool,
                        label = label,
                        state = state,
                        detail = detail,
                        message = message,
                        startedAtEpoch = timeSec,
                        cached = obj["cached"]?.jsonPrimitive?.booleanOrNull == true
                    )
                )
            }
        }
        return calls.takeLast(12)
    }

    fun outlinePages(outline: JsonObject?): List<AgentOutlinePageItem> {
        val arr = outline?.get("pages") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val obj = el as? JsonObject ?: return@mapNotNull null
            val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val claim = obj["claim"]?.jsonPrimitive?.contentOrNull
                ?: obj["intent"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val visual = obj["visual_intent"]?.jsonPrimitive?.contentOrNull.orEmpty()
            AgentOutlinePageItem(title = title, subtitle = claim, intent = visual)
        }
    }
}
