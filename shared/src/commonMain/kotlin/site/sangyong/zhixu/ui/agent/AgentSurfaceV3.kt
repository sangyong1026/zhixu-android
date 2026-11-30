package site.sangyong.zhixu.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import site.sangyong.zhixu.core.platform.VisualCardFullscreenDialog
import site.sangyong.zhixu.core.platform.rememberVisualPngSharer
import site.sangyong.zhixu.core.theme.LightZhixuPalette
import site.sangyong.zhixu.core.theme.LocalZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuPalette
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

data class A2uiFlowchartNode(
    val id: String,
    val label: String,
    val kind: String,
    val tone: String,
    val summary: String? = null,
    val detail: String? = null,
    val detailPoints: List<String> = emptyList()
)

data class A2uiFlowchartEdge(
    val from: String,
    val to: String,
    val label: String? = null,
    val kind: String = "normal"
)

data class A2uiFlowchartSpec(
    val title: String,
    val subtitle: String? = null,
    val direction: String = "vertical",
    val nodes: List<A2uiFlowchartNode>,
    val edges: List<A2uiFlowchartEdge>,
    val initialSelectedNodeId: String? = null
)

data class FlowchartLayerLayout(
    val layers: List<List<A2uiFlowchartNode>>,
    val rankByNodeId: Map<String, Int>,
    val colByNodeId: Map<String, Int>
)

private val STRICT_SURFACE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,96}$")
private val STRICT_COMPONENT_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,64}$")
private val STRICT_FLOW_NODE_ID_REGEX = Regex("^[A-Za-z0-9_-]{1,32}$")

private val VALID_FLOW_NODE_KINDS = setOf("start", "step", "decision", "end")
private val VALID_FLOW_TONES = setOf("neutral", "accent", "green")
private val VALID_FLOW_EDGE_KINDS = setOf("normal", "branch", "loopback")

fun isStrictSurfaceId(value: String): Boolean =
    !containsDisallowedControlChar(value) && STRICT_SURFACE_ID_REGEX.matches(value)

fun isStrictComponentId(value: String): Boolean =
    !containsDisallowedControlChar(value) && STRICT_COMPONENT_ID_REGEX.matches(value)

fun isStrictFlowNodeId(value: String): Boolean =
    !containsDisallowedControlChar(value) && STRICT_FLOW_NODE_ID_REGEX.matches(value)

private fun parseStrictSingleLine(el: JsonElement?, minLen: Int, maxLen: Int): String? {
    val prim = el as? JsonPrimitive ?: return null
    if (!prim.isString) return null
    val raw = prim.contentOrNull ?: return null
    if (raw.isBlank() || containsDisallowedControlChar(raw)) return null
    val len = unicodeCodePointLength(raw)
    return if (len in minLen..maxLen) raw else null
}

/**
 * Strictly parses and validates a v3 Flowchart node specification, including
 * single-line control-char checks, ID full-match validation, unique-start forward
 * reachability, acyclic forward DAG invariant, and loopback forward-ancestor checks.
 * Returns null if any constraint fails (discarding the entire v3 surface).
 */
fun parseAndValidateFlowchartSpec(props: JsonObject): A2uiFlowchartSpec? {
    val title = parseStrictSingleLine(props["title"], 1, 100) ?: return null
    val subtitle = if (props.containsKey("subtitle")) {
        parseStrictSingleLine(props["subtitle"], 1, 120) ?: return null
    } else {
        null
    }
    val direction = if (props.containsKey("direction")) {
        val d = (props["direction"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (d != "vertical" && d != "horizontal") return null
        d
    } else {
        "vertical"
    }

    val rawNodes = props["nodes"] as? JsonArray ?: return null
    if (rawNodes.size !in 2..14) return null

    val nodes = mutableListOf<A2uiFlowchartNode>()
    val seenNodeIds = hashSetOf<String>()
    for (el in rawNodes) {
        val obj = el as? JsonObject ?: return null
        val nid = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictFlowNodeId(nid) || !seenNodeIds.add(nid)) return null

        val label = parseStrictSingleLine(obj["label"], 1, 32) ?: return null
        val kind = (obj["kind"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (kind !in VALID_FLOW_NODE_KINDS) return null

        val tone = if (obj.containsKey("tone")) {
            val t = (obj["tone"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            if (t !in VALID_FLOW_TONES) return null
            t
        } else {
            "neutral"
        }

        val summary = if (obj.containsKey("summary")) {
            parseStrictSingleLine(obj["summary"], 1, 64) ?: return null
        } else {
            null
        }
        val detail = if (obj.containsKey("detail")) {
            parseStrictSingleLine(obj["detail"], 1, 240) ?: return null
        } else {
            null
        }
        val detailPoints = if (obj.containsKey("detailPoints")) {
            val ptsArr = obj["detailPoints"] as? JsonArray ?: return null
            if (ptsArr.size !in 1..4) return null
            ptsArr.map { ptEl ->
                parseStrictSingleLine(ptEl, 1, 100) ?: return null
            }
        } else {
            emptyList()
        }

        nodes.add(
            A2uiFlowchartNode(
                id = nid,
                label = label,
                kind = kind,
                tone = tone,
                summary = summary,
                detail = detail,
                detailPoints = detailPoints
            )
        )
    }

    val rawEdges = props["edges"] as? JsonArray ?: return null
    if (rawEdges.size !in 1..24) return null

    val edges = mutableListOf<A2uiFlowchartEdge>()
    val seenEdges = hashSetOf<Triple<String, String, String>>()
    for (el in rawEdges) {
        val obj = el as? JsonObject ?: return null
        val from = (obj["from"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        val to = (obj["to"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictFlowNodeId(from) || !isStrictFlowNodeId(to)) return null
        if (from !in seenNodeIds || to !in seenNodeIds || from == to) return null

        val kind = if (obj.containsKey("kind")) {
            val k = (obj["kind"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            if (k !in VALID_FLOW_EDGE_KINDS) return null
            k
        } else {
            "normal"
        }
        if (!seenEdges.add(Triple(from, to, kind))) return null

        val label = if (obj.containsKey("label")) {
            parseStrictSingleLine(obj["label"], 1, 24) ?: return null
        } else {
            null
        }
        edges.add(A2uiFlowchartEdge(from = from, to = to, label = label, kind = kind))
    }

    val initialSelectedNodeId = if (props.containsKey("initialSelectedNodeId")) {
        val initId = (props["initialSelectedNodeId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictFlowNodeId(initId) || initId !in seenNodeIds) return null
        initId
    } else {
        null
    }

    // Strict topology invariant 1: Exactly one "start" node
    val startNodes = nodes.filter { it.kind == "start" }
    if (startNodes.size != 1) return null
    val startId = startNodes[0].id

    // Build forward adjacency (excluding loopback edges)
    val forwardAdj = nodes.associate { it.id to mutableListOf<String>() }
    val indegree = nodes.associate { it.id to 0 }.toMutableMap()
    val loopbacks = mutableListOf<A2uiFlowchartEdge>()
    for (e in edges) {
        if (e.kind == "loopback") {
            loopbacks.add(e)
        } else {
            forwardAdj[e.from]?.add(e.to)
            indegree[e.to] = (indegree[e.to] ?: 0) + 1
        }
    }

    // Strict topology invariant 2: Forward edges form a DAG (Kahn's algorithm)
    val queue = ArrayDeque<String>()
    indegree.forEach { (id, deg) -> if (deg == 0) queue.addLast(id) }
    var visitedCount = 0
    while (queue.isNotEmpty()) {
        val cur = queue.removeFirst()
        visitedCount++
        forwardAdj[cur].orEmpty().forEach { nxt ->
            val nextDeg = (indegree[nxt] ?: 0) - 1
            indegree[nxt] = nextDeg
            if (nextDeg == 0) queue.addLast(nxt)
        }
    }
    if (visitedCount != nodes.size) return null

    // Strict topology invariant 3: Unique start reaches ALL nodes over forward edges
    fun forwardReachableFrom(source: String): Set<String> {
        val visited = hashSetOf(source)
        val bfs = ArrayDeque<String>().apply { addLast(source) }
        while (bfs.isNotEmpty()) {
            val cur = bfs.removeFirst()
            forwardAdj[cur].orEmpty().forEach { nxt ->
                if (visited.add(nxt)) bfs.addLast(nxt)
            }
        }
        return visited
    }
    if (forwardReachableFrom(startId).size != nodes.size) return null

    // Strict topology invariant 4: Every loopback edge (u -> v) must target a forward ancestor v of u
    for (lb in loopbacks) {
        if (lb.from !in forwardReachableFrom(lb.to)) return null
    }

    return A2uiFlowchartSpec(
        title = title,
        subtitle = subtitle,
        direction = direction,
        nodes = nodes,
        edges = edges,
        initialSelectedNodeId = initialSelectedNodeId
    )
}

/**
 * Deterministic longest-path layering over forward edges (excluding loopback).
 */
fun computeFlowchartLayout(spec: A2uiFlowchartSpec): FlowchartLayerLayout {
    val forwardAdj = spec.nodes.associate { it.id to mutableListOf<String>() }
    val indegree = spec.nodes.associate { it.id to 0 }.toMutableMap()
    spec.edges.filter { it.kind != "loopback" }.forEach { e ->
        forwardAdj[e.from]?.add(e.to)
        indegree[e.to] = (indegree[e.to] ?: 0) + 1
    }

    val rank = spec.nodes.associate { it.id to 0 }.toMutableMap()
    val queue = ArrayDeque<String>()
    indegree.forEach { (id, deg) -> if (deg == 0) queue.addLast(id) }
    while (queue.isNotEmpty()) {
        val u = queue.removeFirst()
        val uRank = rank[u] ?: 0
        forwardAdj[u].orEmpty().forEach { v ->
            if ((rank[v] ?: 0) < uRank + 1) {
                rank[v] = uRank + 1
            }
            val nextDeg = (indegree[v] ?: 0) - 1
            indegree[v] = nextDeg
            if (nextDeg == 0) queue.addLast(v)
        }
    }

    val maxRank = rank.values.maxOrNull() ?: 0
    val layers = (0..maxRank).map { r ->
        spec.nodes.filter { (rank[it.id] ?: 0) == r }
    }.filter { it.isNotEmpty() }

    val rankByNodeId = mutableMapOf<String, Int>()
    val colByNodeId = mutableMapOf<String, Int>()
    layers.forEachIndexed { rIdx, layer ->
        layer.forEachIndexed { cIdx, node ->
            rankByNodeId[node.id] = rIdx
            colByNodeId[node.id] = cIdx
        }
    }
    return FlowchartLayerLayout(
        layers = layers,
        rankByNodeId = rankByNodeId,
        colByNodeId = colByNodeId
    )
}

fun buildFlowchartAccessibilitySummary(
    spec: A2uiFlowchartSpec,
    layout: FlowchartLayerLayout
): String {
    val nodeById = spec.nodes.associateBy { it.id }
    val stepText = layout.layers.flatten().joinToString("；") { node ->
        val kindName = flowKindLabel(node.kind)
        val outText = spec.edges.filter { it.from == node.id }.joinToString("、") { e ->
            val targetLabel = nodeById[e.to]?.label ?: e.to
            val edgeTag = e.label?.let { "（$it）" } ?: ""
            if (e.kind == "loopback") "回退至$targetLabel$edgeTag" else "流向$targetLabel$edgeTag"
        }
        if (outText.isNotBlank()) "$kindName「${node.label}」：$outText" else "$kindName「${node.label}」"
    }
    val lbCount = spec.edges.count { it.kind == "loopback" }
    val loopHint = if (lbCount > 0) "，含 $lbCount 条回退路径" else ""
    return "${spec.title}，共 ${spec.nodes.size} 个节点$loopHint。$stepText"
}

private fun flowKindLabel(kind: String): String = when (kind) {
    "start" -> "起点"
    "decision" -> "判断"
    "end" -> "终点"
    else -> "步骤"
}

private data class FlowPalette(
    val bg: Color,
    val border: Color,
    val accent: Color,
    val badgeBg: Color
)

private fun flowTonePalette(
    tone: String,
    palette: ZhixuPalette = LightZhixuPalette
): FlowPalette = when (tone) {
    "accent" -> FlowPalette(
        bg = palette.redWash,
        border = palette.cinnabarRed.copy(alpha = 0.52f),
        accent = palette.cinnabarRed,
        badgeBg = palette.sheetWhite.copy(alpha = 0.78f)
    )
    "green" -> FlowPalette(
        bg = palette.liveGreenWash,
        border = palette.liveGreen.copy(alpha = 0.52f),
        accent = palette.liveGreen,
        badgeBg = palette.sheetWhite.copy(alpha = 0.78f)
    )
    else -> FlowPalette(
        bg = palette.paperBg,
        border = palette.chartBaseline,
        accent = palette.inkPrimary,
        badgeBg = palette.panelBg
    )
}

private data class FlowNodeRectDp(
    val left: Dp,
    val top: Dp,
    val width: Dp,
    val height: Dp
) {
    val centerX: Dp get() = left + width / 2
    val bottom: Dp get() = top + height
    val right: Dp get() = left + width
    val centerY: Dp get() = top + height / 2
}

private data class AnnotatedFlowPathItem(
    val number: Int,
    val edge: A2uiFlowchartEdge,
    val fromLabel: String,
    val toLabel: String,
    val isLoopback: Boolean
)

@Composable
fun RenderNativeFlowchartCard(
    spec: A2uiFlowchartSpec,
    canFollowUp: Boolean = false,
    onFollowUpNode: ((nodeId: String, nodeLabel: String) -> Unit)? = null
) {
    val layout = remember(spec) { computeFlowchartLayout(spec) }
    var selectedNodeId by remember(spec) { mutableStateOf(spec.initialSelectedNodeId) }
    var showFullscreen by remember(spec) { mutableStateOf(false) }
    var isExporting by remember(spec) { mutableStateOf(false) }
    val summaryDesc = remember(spec, layout) { buildFlowchartAccessibilitySummary(spec, layout) }
    val density = LocalDensity.current
    val shareVisualPng = rememberVisualPngSharer()
    val themePalette = LocalZhixuColors.current
    val scope = rememberCoroutineScope()
    val captureLayer = rememberGraphicsLayer()
    val textMeasurer = rememberTextMeasurer()

    val loopbacks = remember(spec) { spec.edges.filter { it.kind == "loopback" } }
    val adjacentEdges = remember(spec, layout) {
        spec.edges.filter { e ->
            if (e.kind == "loopback") return@filter false
            val rFrom = layout.rankByNodeId[e.from] ?: 0
            val rTo = layout.rankByNodeId[e.to] ?: 0
            (rTo - rFrom) <= 1
        }
    }
    val skipEdges = remember(spec, layout) {
        spec.edges.filter { e ->
            if (e.kind == "loopback") return@filter false
            val rFrom = layout.rankByNodeId[e.from] ?: 0
            val rTo = layout.rankByNodeId[e.to] ?: 0
            (rTo - rFrom) > 1
        }
    }
    val annotatedPaths = remember(spec, loopbacks, skipEdges) {
        val nodeById = spec.nodes.associateBy { it.id }
        val items = mutableListOf<AnnotatedFlowPathItem>()
        var num = 1
        loopbacks.forEach { e ->
            items.add(
                AnnotatedFlowPathItem(
                    number = num++,
                    edge = e,
                    fromLabel = nodeById[e.from]?.label ?: e.from,
                    toLabel = nodeById[e.to]?.label ?: e.to,
                    isLoopback = true
                )
            )
        }
        skipEdges.filter { !it.label.isNullOrBlank() }.forEach { e ->
            items.add(
                AnnotatedFlowPathItem(
                    number = num++,
                    edge = e,
                    fromLabel = nodeById[e.from]?.label ?: e.from,
                    toLabel = nodeById[e.to]?.label ?: e.to,
                    isLoopback = false
                )
            )
        }
        items
    }
    val badgeNumByEdge = remember(annotatedPaths) {
        annotatedPaths.associate { it.edge to it.number }
    }

    fun triggerSharePng() {
        if (isExporting) return
        isExporting = true
        scope.launch {
            runCatching {
                val img = captureLayer.toImageBitmap()
                shareVisualPng(
                    spec.title,
                    spec.subtitle,
                    img,
                    density.density,
                    themePalette.isDark
                )
            }
            isExporting = false
        }
    }

    @Composable
    fun FlowchartBodyContent(isFullscreen: Boolean) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val containerWidthDp = maxWidth
            val hasLoopbacks = loopbacks.isNotEmpty()
            val leftPadDp = if (skipEdges.isNotEmpty()) {
                (24.dp + 12.dp * skipEdges.size.coerceAtMost(3))
            } else {
                8.dp
            }
            val rightGutterDp = if (hasLoopbacks) (66.dp + 16.dp * loopbacks.size).coerceAtMost(112.dp) else 8.dp
            val colGapDp = 12.dp
            val rowGapDp = 50.dp
            val nodeHeightDp = 78.dp
            val topPadDp = 8.dp
            val bottomPadDp = 12.dp

            val maxCols = layout.layers.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
            val availPlotDp = (containerWidthDp - leftPadDp - rightGutterDp).coerceAtLeast(180.dp)
            val nodeWidthDp = when (maxCols) {
                1 -> availPlotDp.coerceIn(190.dp, 250.dp)
                2 -> ((availPlotDp - colGapDp) / 2).coerceIn(128.dp, 176.dp)
                else -> ((availPlotDp - colGapDp * (maxCols - 1)) / maxCols).coerceAtLeast(120.dp)
            }
            val requiredPlotDp = nodeWidthDp * maxCols + colGapDp * (maxCols - 1)
            val totalCanvasWidthDp = maxOf(containerWidthDp, leftPadDp + requiredPlotDp + rightGutterDp)
            val plotWidthDp = totalCanvasWidthDp - leftPadDp - rightGutterDp
            val totalCanvasHeightDp =
                topPadDp + bottomPadDp + nodeHeightDp * layout.layers.size + rowGapDp * (layout.layers.size - 1).coerceAtLeast(0)

            val nodeRects = remember(layout, totalCanvasWidthDp, nodeWidthDp, leftPadDp) {
                val map = linkedMapOf<String, FlowNodeRectDp>()
                layout.layers.forEachIndexed { rIdx, layer ->
                    val layerW = nodeWidthDp * layer.size + colGapDp * (layer.size - 1).coerceAtLeast(0)
                    val startX = leftPadDp + (plotWidthDp - layerW) / 2
                    val y = topPadDp + (nodeHeightDp + rowGapDp) * rIdx
                    layer.forEachIndexed { cIdx, node ->
                        val x = startX + (nodeWidthDp + colGapDp) * cIdx
                        map[node.id] = FlowNodeRectDp(x, y, nodeWidthDp, nodeHeightDp)
                    }
                }
                map
            }

            val edgeTextStyle = remember(themePalette) {
                TextStyle(
                    fontSize = 10.sp,
                    color = themePalette.inkMuted
                )
            }
            val badgeNumStyle = remember {
                TextStyle(
                    fontSize = 10.5.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
            val loopbackIndexMap = remember(loopbacks) {
                loopbacks.mapIndexed { index, edge -> edge to index }.toMap()
            }
            val skipIndexMap = remember(skipEdges) {
                skipEdges.mapIndexed { index, edge -> edge to index }.toMap()
            }

            val captureModifier = if (!isFullscreen) {
                Modifier.drawWithContent {
                    captureLayer.record {
                        this@drawWithContent.drawContent()
                    }
                    drawLayer(captureLayer)
                }
            } else {
                Modifier
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Box(
                    modifier = captureModifier
                        .background(ZhixuColors.SheetWhite)
                        .size(width = totalCanvasWidthDp, height = totalCanvasHeightDp)
                ) {
                    // Bottom Canvas: edge lines and arrowheads behind nodes
                    Canvas(modifier = Modifier.size(width = totalCanvasWidthDp, height = totalCanvasHeightDp)) {
                        val plotLeftPx = leftPadDp.toPx()
                        val plotRightPx = (leftPadDp + plotWidthDp).toPx()
                        val arrowLen = 7.dp.toPx()
                        val arrowSpread = 0.48f

                        fun drawArrowHead(tip: Offset, fromAngleRef: Offset, color: Color) {
                            val angle = atan2(tip.y - fromAngleRef.y, tip.x - fromAngleRef.x)
                            val p1 = Offset(
                                tip.x - arrowLen * cos(angle - arrowSpread),
                                tip.y - arrowLen * sin(angle - arrowSpread)
                            )
                            val p2 = Offset(
                                tip.x - arrowLen * cos(angle + arrowSpread),
                                tip.y - arrowLen * sin(angle + arrowSpread)
                            )
                            val path = Path().apply {
                                moveTo(tip.x, tip.y)
                                lineTo(p1.x, p1.y)
                                lineTo(p2.x, p2.y)
                                close()
                            }
                            drawPath(path = path, color = color)
                        }

                        // 1. Adjacent forward normal/branch edges
                        adjacentEdges.forEach { edge ->
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val start = Offset(fromRect.centerX.toPx(), fromRect.bottom.toPx())
                            val end = Offset(toRect.centerX.toPx(), toRect.top.toPx())
                            val highlighted = edge.from == selectedNodeId || edge.to == selectedNodeId
                            val lineColor = when {
                                highlighted -> themePalette.cinnabarRed.copy(alpha = 0.78f)
                                edge.kind == "branch" -> themePalette.inkMuted.copy(alpha = 0.78f)
                                else -> themePalette.inkSubtle.copy(alpha = 0.75f)
                            }
                            val midY = (start.y + end.y) / 2f
                            val c1 = Offset(start.x, midY)
                            val c2 = Offset(end.x, midY)
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                cubicTo(c1.x, c1.y, c2.x, c2.y, end.x, end.y - 2.dp.toPx())
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(
                                    width = if (highlighted) 2.dp.toPx() else 1.5.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawArrowHead(end, c2, lineColor)
                        }

                        // 2. Multi-rank skip forward edges routed cleanly down left outer bypass gutter
                        skipEdges.forEach { edge ->
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val laneIdx = skipIndexMap[edge] ?: 0
                            val start = Offset(fromRect.left.toPx(), fromRect.centerY.toPx())
                            val end = Offset(toRect.left.toPx(), toRect.centerY.toPx())
                            val laneX = (plotLeftPx - 14.dp.toPx() - (laneIdx % 3) * 12.dp.toPx())
                                .coerceAtLeast(8.dp.toPx())
                            val cornerR = 12.dp.toPx()
                            val highlighted = edge.from == selectedNodeId || edge.to == selectedNodeId
                            val lineColor = if (highlighted) {
                                themePalette.cinnabarRed.copy(alpha = 0.85f)
                            } else {
                                themePalette.inkMuted
                            }
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                lineTo((laneX + cornerR).coerceAtMost(start.x), start.y)
                                quadraticTo(laneX, start.y, laneX, start.y + cornerR)
                                lineTo(laneX, (end.y - cornerR).coerceAtLeast(start.y + cornerR))
                                quadraticTo(laneX, end.y, (laneX + cornerR).coerceAtMost(end.x), end.y)
                                lineTo(end.x - 2.dp.toPx(), end.y)
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(
                                    width = if (highlighted) 2.dp.toPx() else 1.6.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                            drawArrowHead(end, Offset(laneX, end.y), lineColor)
                        }

                        // 3. Loopback edges routed cleanly down the outer right gutter
                        loopbacks.forEach { edge ->
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val laneIdx = loopbackIndexMap[edge] ?: 0
                            val start = Offset(fromRect.right.toPx(), fromRect.centerY.toPx())
                            val end = Offset(toRect.right.toPx(), toRect.centerY.toPx())
                            val laneX = (plotRightPx + 18.dp.toPx() + laneIdx * 16.dp.toPx())
                                .coerceAtMost(size.width - 14.dp.toPx())
                            val cornerR = 14.dp.toPx()
                            val lineColor = if (edge.from == selectedNodeId || edge.to == selectedNodeId) {
                                themePalette.cinnabarRed
                            } else {
                                themePalette.cinnabarRed.copy(alpha = 0.78f)
                            }
                            val path = Path().apply {
                                moveTo(start.x, start.y)
                                lineTo((laneX - cornerR).coerceAtLeast(start.x), start.y)
                                quadraticTo(laneX, start.y, laneX, start.y - cornerR)
                                lineTo(laneX, end.y + cornerR)
                                quadraticTo(laneX, end.y, (laneX - cornerR).coerceAtLeast(end.x), end.y)
                                lineTo(end.x + 2.dp.toPx(), end.y)
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(
                                    width = 1.7.dp.toPx(),
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round,
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                                )
                            )
                            drawArrowHead(end, Offset(laneX, end.y), lineColor)
                        }
                    }

                    // Middle layer: clickable Compose node overlays
                    spec.nodes.forEach { node ->
                        val rect = nodeRects[node.id] ?: return@forEach
                        val palette = flowTonePalette(node.tone, themePalette)
                        val isSelected = node.id == selectedNodeId
                        val shape = when (node.kind) {
                            "start", "end" -> RoundedCornerShape(24.dp)
                            "decision" -> RoundedCornerShape(10.dp)
                            else -> RoundedCornerShape(12.dp)
                        }
                        Surface(
                            shape = shape,
                            color = palette.bg,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) palette.accent else palette.border
                            ),
                            shadowElevation = if (isSelected) 3.dp else 0.dp,
                            modifier = Modifier
                                .offset(x = rect.left, y = rect.top)
                                .size(width = rect.width, height = rect.height)
                                .clip(shape)
                                .semantics { selected = isSelected }
                                .clickable(role = Role.Button) {
                                    selectedNodeId = node.id
                                }
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    when (node.kind) {
                                        "decision" -> Text(
                                            text = "◆",
                                            fontSize = 10.sp,
                                            color = palette.accent,
                                            fontWeight = FontWeight.Bold
                                        )
                                        "start", "end" -> Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(palette.accent)
                                        )
                                    }
                                    Text(
                                        text = node.label,
                                        fontSize = 11.5.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ZhixuColors.InkPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                                if (!node.summary.isNullOrBlank()) {
                                    Text(
                                        text = node.summary,
                                        fontSize = 10.sp,
                                        lineHeight = 12.5.sp,
                                        color = ZhixuColors.InkMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(top = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Top overlay Canvas: crisp non-overlapping branch pills & numbered circle badges
                    Canvas(modifier = Modifier.size(width = totalCanvasWidthDp, height = totalCanvasHeightDp)) {
                        val plotLeftPx = leftPadDp.toPx()
                        val plotRightPx = (leftPadDp + plotWidthDp).toPx()

                        fun ellipsizeForWidth(raw: String, maxTextWidth: Float): String {
                            if (textMeasurer.measure(raw, style = edgeTextStyle, maxLines = 1).size.width <= maxTextWidth) {
                                return raw
                            }
                            var end = raw.length
                            while (end > 1 && textMeasurer.measure("${raw.take(end)}…", style = edgeTextStyle, maxLines = 1).size.width > maxTextWidth) {
                                end--
                            }
                            return if (end <= 1) raw.take(1) else "${raw.take(end)}…"
                        }

                        fun drawOverlayPill(label: String, center: Offset, maxPillW: Float) {
                            val padX = 7.dp.toPx()
                            val pillH = 18.dp.toPx()
                            val allowedW = maxPillW.coerceAtLeast(36.dp.toPx())
                            val clipped = ellipsizeForWidth(label, (allowedW - padX * 2).coerceAtLeast(16.dp.toPx()))
                            val textLayout = textMeasurer.measure(clipped, style = edgeTextStyle, maxLines = 1)
                            val textW = textLayout.size.width.toFloat()
                            val pillW = (textW + padX * 2).coerceAtMost(allowedW)
                            val cx = center.x.coerceIn(pillW / 2 + 2.dp.toPx(), size.width - pillW / 2 - 2.dp.toPx())
                            val cy = center.y.coerceIn(pillH / 2 + 2.dp.toPx(), size.height - pillH / 2 - 2.dp.toPx())
                            val left = cx - pillW / 2
                            val top = cy - pillH / 2
                            drawRoundRect(
                                color = themePalette.paperBg,
                                topLeft = Offset(left, top),
                                size = androidx.compose.ui.geometry.Size(pillW, pillH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx(), 9.dp.toPx())
                            )
                            drawRoundRect(
                                color = themePalette.chartBaseline,
                                topLeft = Offset(left, top),
                                size = androidx.compose.ui.geometry.Size(pillW, pillH),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx(), 9.dp.toPx()),
                                style = Stroke(width = 0.8.dp.toPx())
                            )
                            drawText(
                                textLayoutResult = textLayout,
                                topLeft = Offset(
                                    x = (cx - textLayout.size.width / 2f).coerceIn(0f, (size.width - textLayout.size.width).coerceAtLeast(0f)),
                                    y = (cy - textLayout.size.height / 2f).coerceIn(0f, (size.height - textLayout.size.height).coerceAtLeast(0f))
                                )
                            )
                        }

                        fun drawNumberBadge(number: Int, center: Offset, bgColor: Color) {
                            val r = 9.dp.toPx()
                            val cx = center.x.coerceIn(r + 2.dp.toPx(), size.width - r - 2.dp.toPx())
                            val cy = center.y.coerceIn(r + 2.dp.toPx(), size.height - r - 2.dp.toPx())
                            drawCircle(color = themePalette.sheetWhite, radius = r + 1.5.dp.toPx(), center = Offset(cx, cy))
                            drawCircle(color = bgColor, radius = r, center = Offset(cx, cy))
                            val numLayout = textMeasurer.measure(number.toString(), style = badgeNumStyle, maxLines = 1)
                            drawText(
                                textLayoutResult = numLayout,
                                topLeft = Offset(
                                    x = (cx - numLayout.size.width / 2f).coerceIn(0f, (size.width - numLayout.size.width).coerceAtLeast(0f)),
                                    y = (cy - numLayout.size.height / 2f).coerceIn(0f, (size.height - numLayout.size.height).coerceAtLeast(0f))
                                )
                            )
                        }

                        // Adjacent branch pills anchored cleanly above target node (or curve midpoint for single-out)
                        adjacentEdges.forEach { edge ->
                            val lbl = edge.label ?: return@forEach
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val outAdjCount = adjacentEdges.count { it.from == edge.from }
                            val center = if (outAdjCount > 1) {
                                Offset(toRect.centerX.toPx(), toRect.top.toPx() - 16.dp.toPx())
                            } else {
                                Offset(
                                    (fromRect.centerX.toPx() + toRect.centerX.toPx()) / 2f,
                                    (fromRect.bottom.toPx() + toRect.top.toPx()) / 2f
                                )
                            }
                            val maxW = if (outAdjCount > 1) {
                                (toRect.width.toPx() - 4.dp.toPx())
                            } else {
                                136.dp.toPx()
                            }
                            drawOverlayPill(label = lbl, center = center, maxPillW = maxW)
                        }

                        // Numbered circle badges for skip edges
                        skipEdges.forEach { edge ->
                            val num = badgeNumByEdge[edge] ?: return@forEach
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val laneIdx = skipIndexMap[edge] ?: 0
                            val laneX = (plotLeftPx - 14.dp.toPx() - (laneIdx % 3) * 12.dp.toPx())
                                .coerceAtLeast(8.dp.toPx())
                            val midY = (fromRect.centerY.toPx() + toRect.centerY.toPx()) / 2f
                            drawNumberBadge(number = num, center = Offset(laneX, midY), bgColor = themePalette.inkMuted)
                        }

                        // Numbered circle badges for loopback edges
                        loopbacks.forEach { edge ->
                            val num = badgeNumByEdge[edge] ?: return@forEach
                            val fromRect = nodeRects[edge.from] ?: return@forEach
                            val toRect = nodeRects[edge.to] ?: return@forEach
                            val laneIdx = loopbackIndexMap[edge] ?: 0
                            val laneX = (plotRightPx + 18.dp.toPx() + laneIdx * 16.dp.toPx())
                                .coerceAtMost(size.width - 14.dp.toPx())
                            val midY = (fromRect.centerY.toPx() + toRect.centerY.toPx()) / 2f
                            drawNumberBadge(number = num, center = Offset(laneX, midY), bgColor = themePalette.cinnabarRed)
                        }
                    }
                }
            }
        }

        // Compact path legend for numbered loopback / skip edges so labels are never truncated
        if (annotatedPaths.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ZhixuColors.PaperBg,
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    annotatedPaths.forEach { item ->
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .background(if (item.isLoopback) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = item.number.toString(),
                                    style = TextStyle(
                                        fontSize = 10.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White
                                    ),
                                    textAlign = TextAlign.Center
                                )
                            }
                            val kindText = if (item.isLoopback) "回退" else "跨层"
                            val reason = item.edge.label?.let { " · $it" }.orEmpty()
                            Text(
                                text = "$kindText：${item.fromLabel} → ${item.toLabel}$reason",
                                fontSize = 11.5.sp,
                                lineHeight = 15.sp,
                                color = ZhixuColors.InkPrimary
                            )
                        }
                    }
                }
            }
        }

        // Expandable local node detail panel (interactive both live and in history replay)
        val activeNode = spec.nodes.firstOrNull { it.id == selectedNodeId }
        if (activeNode != null) {
            val palette = flowTonePalette(activeNode.tone, themePalette)
            val outLinks = remember(spec, activeNode.id) {
                val nodeById = spec.nodes.associateBy { it.id }
                spec.edges.filter { it.from == activeNode.id }.map { e ->
                    val targetName = nodeById[e.to]?.label ?: e.to
                    val edgePrefix = if (e.kind == "loopback") "回退至" else "流向"
                    val tag = e.label?.let { "（$it）" } ?: ""
                    "$edgePrefix「$targetName」$tag"
                }
            }
            val hasNoteworthyOutgoing = remember(spec, activeNode.id) {
                spec.edges.any { it.from == activeNode.id && (it.kind == "loopback" || !it.label.isNullOrBlank()) }
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZhixuColors.PaperBg,
                border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (activeNode.tone == "neutral") ZhixuColors.PanelBg else palette.bg,
                            border = BorderStroke(0.75.dp, palette.border)
                        ) {
                            Text(
                                text = flowKindLabel(activeNode.kind),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = palette.accent,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                        Text(
                            text = activeNode.label,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZhixuColors.InkPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (canFollowUp && onFollowUpNode != null) {
                            ZhixuLightButton(
                                onClick = { onFollowUpNode(activeNode.id, activeNode.label) },
                                activeTint = true,
                                chromeHeight = 28.dp,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("追问节点", fontSize = 11.sp)
                            }
                        }
                    }
                    if (!activeNode.summary.isNullOrBlank()) {
                        val summaryInlines = remember(activeNode.summary) {
                            AgentMarkdownParser.parseInlines(activeNode.summary)
                        }
                        RichInlineText(
                            inlines = summaryInlines,
                            style = TextStyle(
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                fontWeight = FontWeight.Medium,
                                color = palette.accent
                            ),
                            formatBareMathScripts = true
                        )
                    }
                    if (!activeNode.detail.isNullOrBlank()) {
                        val detailInlines = remember(activeNode.detail) {
                            AgentMarkdownParser.parseInlines(activeNode.detail)
                        }
                        RichInlineText(
                            inlines = detailInlines,
                            style = TextStyle(
                                fontSize = 12.5.sp,
                                lineHeight = 20.sp,
                                color = ZhixuColors.InkPrimary
                            ),
                            formatBareMathScripts = true
                        )
                    }
                    if (activeNode.detailPoints.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            activeNode.detailPoints.forEach { pt ->
                                val ptInlines = remember(pt) {
                                    AgentMarkdownParser.parseInlines(pt)
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .padding(top = 7.dp)
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(palette.accent)
                                    )
                                    RichInlineText(
                                        inlines = ptInlines,
                                        style = TextStyle(
                                            fontSize = 12.sp,
                                            lineHeight = 19.sp,
                                            color = ZhixuColors.InkPrimary
                                        ),
                                        formatBareMathScripts = true
                                    )
                                }
                            }
                        }
                    }
                    if (outLinks.isNotEmpty() && (hasNoteworthyOutgoing || (activeNode.detail.isNullOrBlank() && activeNode.detailPoints.isEmpty()))) {
                        Text(
                            text = "路径流向：${outLinks.joinToString(" · ")}",
                            fontSize = 11.5.sp,
                            lineHeight = 16.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }
                }
            }
        } else {
            Text(
                text = "点击上方任意节点查看说明",
                fontSize = 11.5.sp,
                color = ZhixuColors.InkMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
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
                .padding(12.dp)
                .semantics { contentDescription = summaryDesc },
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = spec.title,
                        fontFamily = ZhixuSerif,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkPrimary
                    )
                    if (!spec.subtitle.isNullOrBlank()) {
                        Text(
                            text = spec.subtitle,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }
                }
                VisualCardActionButtons(
                    isExporting = isExporting,
                    onExpand = { showFullscreen = true },
                    onSharePng = ::triggerSharePng
                )
            }

            FlowchartBodyContent(isFullscreen = false)
        }
    }

    if (showFullscreen) {
        VisualCardFullscreenDialog(
            title = spec.title,
            subtitle = spec.subtitle,
            isExporting = isExporting,
            onSharePng = ::triggerSharePng,
            onDismiss = { showFullscreen = false }
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FlowchartBodyContent(isFullscreen = true)
                }
            }
        }
    }
}
