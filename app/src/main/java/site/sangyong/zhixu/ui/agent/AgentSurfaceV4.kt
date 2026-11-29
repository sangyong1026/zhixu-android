package site.sangyong.zhixu.ui.agent

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import site.sangyong.zhixu.core.theme.LocalZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOG_V4
import site.sangyong.zhixu.data.model.AgentWebSourceItem
import java.math.BigDecimal
import kotlin.math.floor

data class A2uiTableColumn(
    val id: String,
    val label: String,
    val numeric: Boolean,
    val unit: String? = null,
    val highlightBest: String? = null
)

sealed interface A2uiTableCellValue {
    data class NumberVal(val value: Double, val rawText: String) : A2uiTableCellValue
    data class TextVal(val value: String) : A2uiTableCellValue
    data object Empty : A2uiTableCellValue
}

data class A2uiTableRow(
    val id: String,
    val cells: Map<String, A2uiTableCellValue>
)

data class A2uiTableSortSpec(
    val columnId: String,
    val direction: String
)

sealed interface A2uiV4ComponentSpec

data class A2uiDataTableSpec(
    val id: String,
    val title: String,
    val columns: List<A2uiTableColumn>,
    val rows: List<A2uiTableRow>,
    val defaultSort: A2uiTableSortSpec? = null
) : A2uiV4ComponentSpec

data class A2uiSectionItem(
    val id: String,
    val label: String,
    val body: String,
    val points: List<String> = emptyList()
)

data class A2uiSectionGroupSpec(
    val id: String,
    val type: String, // "Tabs" | "Accordion"
    val title: String,
    val items: List<A2uiSectionItem>,
    val initialItemId: String? = null
) : A2uiV4ComponentSpec

data class A2uiTimelineMilestone(
    val id: String,
    val year: Int,
    val title: String,
    val summary: String,
    val sourceRefs: List<String>,
    val representativeWork: String? = null
)

data class A2uiTimelineSpec(
    val id: String,
    val title: String,
    val items: List<A2uiTimelineMilestone>
) : A2uiV4ComponentSpec

internal data class TimelineSourceBadge(
    val refId: String,
    val label: String,
    val url: String? = null
)

internal fun resolveTimelineSourceBadges(
    sourceRefs: List<String>,
    webSourcesById: Map<String, AgentWebSourceItem>
): List<TimelineSourceBadge> {
    if (sourceRefs.isEmpty()) return emptyList()
    return sourceRefs.mapNotNull { rawRef ->
        val ref = rawRef.trim()
        if (ref.isEmpty() || ref.equals("general", ignoreCase = true)) {
            return@mapNotNull null
        }
        val matched = webSourcesById[ref]
        if (matched != null) {
            TimelineSourceBadge(
                refId = ref,
                label = matched.title.trim().ifBlank { matched.host.ifBlank { matched.url } },
                url = matched.url
            )
        } else {
            TimelineSourceBadge(
                refId = ref,
                label = "来源 $ref",
                url = null
            )
        }
    }
}

internal fun timelineHasExternalSourceRefs(
    surfaces: List<AgentSurfaceBlock.DeclarativeSurface>
): Boolean = surfaces.any { surface ->
    surface.components.any { node ->
        if (node.type != "Timeline") return@any false
        val spec = parseAndValidateTimelineSpec(node.props) ?: return@any false
        spec.items.any { item ->
            item.sourceRefs.any { rawRef ->
                val ref = rawRef.trim()
                ref.isNotEmpty() && !ref.equals("general", ignoreCase = true)
            }
        }
    }
}

private val STRICT_V4_KEY_REGEX = Regex("\\A[A-Za-z0-9_-]{1,32}\\z")
private val FORBIDDEN_V4_KEYS = setOf("__proto__", "constructor", "prototype")
private val V4_SNAPSHOT_KEYS = setOf("id", "type", "surfaceId", "catalogId", "components", "dataModel")
private val V4_TABLE_KEYS = setOf("id", "type", "title", "columns", "rows", "defaultSort")
private val V4_REQUIRED_TABLE_KEYS = setOf("id", "type", "title", "columns", "rows")
private val V4_COLUMN_KEYS = setOf("id", "label", "numeric", "unit", "highlightBest")
private val V4_REQUIRED_COLUMN_KEYS = setOf("id", "label", "numeric")
private val V4_ROW_KEYS = setOf("id", "cells")
private val V4_SORT_KEYS = setOf("columnId", "direction")
private val V4_GROUP_KEYS = setOf("id", "type", "title", "items", "initialItemId")
private val V4_REQUIRED_GROUP_KEYS = setOf("id", "type", "title", "items")
private val V4_SECTION_KEYS = setOf("id", "label", "body", "points")
private val V4_REQUIRED_SECTION_KEYS = setOf("id", "label", "body")
private val V4_TIMELINE_KEYS = setOf("id", "type", "title", "items")
private val V4_MILESTONE_KEYS = setOf("id", "year", "title", "summary", "sourceRefs", "representativeWork")
private val V4_REQUIRED_MILESTONE_KEYS = setOf("id", "year", "title", "summary", "sourceRefs")
private val MIN_SAFE_INT_BD = BigDecimal("-9007199254740991")
private val MAX_SAFE_INT_BD = BigDecimal("9007199254740991")
private const val V4_MAX_SNAPSHOT_BYTES = 16384

private fun isStrictV4Key(value: String): Boolean =
    !containsDisallowedControlChar(value) &&
        STRICT_V4_KEY_REGEX.matches(value) &&
        value !in FORBIDDEN_V4_KEYS

private fun containsDisallowedMultilineControlChar(text: String): Boolean {
    var i = 0
    while (i < text.length) {
        val cp = text.codePointAt(i)
        if (cp in 0x00..0x09 || cp in 0x0B..0x1F || cp in 0x7F..0x9F || cp == 0x2028 || cp == 0x2029 || cp in 0xD800..0xDFFF) {
            return true
        }
        i += Character.charCount(cp)
    }
    return false
}

private fun parseStrictV4String(el: kotlinx.serialization.json.JsonElement?, minLen: Int, maxLen: Int): String? {
    val prim = el as? JsonPrimitive ?: return null
    if (!prim.isString) return null
    val raw = prim.contentOrNull ?: return null
    if (raw.isBlank() || containsDisallowedControlChar(raw)) return null
    val len = unicodeCodePointLength(raw)
    return if (len in minLen..maxLen) raw else null
}

private fun parseStrictV4MultilineString(el: kotlinx.serialization.json.JsonElement?, minLen: Int, maxLen: Int): String? {
    val prim = el as? JsonPrimitive ?: return null
    if (!prim.isString) return null
    val raw = prim.contentOrNull ?: return null
    if (raw.isBlank() || containsDisallowedMultilineControlChar(raw)) return null
    val len = unicodeCodePointLength(raw)
    return if (len in minLen..maxLen) raw else null
}

private fun parseStrictJsonNumber(el: kotlinx.serialization.json.JsonElement?): Pair<Double, String>? {
    val prim = el as? JsonPrimitive ?: return null
    if (prim.isString) return null
    if (prim.booleanOrNull != null || prim.content == "null") return null
    val bd = runCatching { BigDecimal(prim.content) }.getOrNull() ?: return null
    if (bd < MIN_SAFE_INT_BD || bd > MAX_SAFE_INT_BD) return null
    val d = bd.toDouble()
    if (!d.isFinite()) return null
    return d to prim.content
}

private fun parseStrictIntInRange(el: kotlinx.serialization.json.JsonElement?, range: IntRange): Int? {
    val prim = el as? JsonPrimitive ?: return null
    if (prim.isString || prim.booleanOrNull != null || prim.content == "null") return null
    val intVal = prim.content.toIntOrNull() ?: return null
    return if (intVal in range) intVal else null
}

/**
 * Validates any complete zhixu.paper.v4 research surface snapshot per catalog.v4.json.
 */
internal fun validateV4ResearchSnapshot(surfaceObj: JsonObject): A2uiV4ComponentSpec? {
    val encodedBytes = runCatching {
        Json.encodeToString(JsonObject.serializer(), surfaceObj).encodeToByteArray().size
    }.getOrNull() ?: return null
    if (encodedBytes > V4_MAX_SNAPSHOT_BYTES) return null

    if (surfaceObj.keys != V4_SNAPSHOT_KEYS) return null
    parseStrictIntInRange(surfaceObj["id"], 1..Int.MAX_VALUE) ?: return null

    val typeStr = (surfaceObj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (typeStr != "createSurface") return null

    val surfaceId = (surfaceObj["surfaceId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (!isStrictSurfaceId(surfaceId)) return null

    val catalogId = (surfaceObj["catalogId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (catalogId != AGENT_A2UI_CATALOG_V4) return null

    val dataModel = surfaceObj["dataModel"] as? JsonObject ?: return null
    if (dataModel.isNotEmpty()) return null

    val components = surfaceObj["components"] as? JsonArray ?: return null
    if (components.size != 1) return null
    val compObj = components[0] as? JsonObject ?: return null
    return when ((compObj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull) {
        "DataTable" -> parseAndValidateDataTableSpec(compObj)
        "Tabs" -> parseAndValidateSectionGroupSpec(compObj, "Tabs")
        "Accordion" -> parseAndValidateSectionGroupSpec(compObj, "Accordion")
        "Timeline" -> parseAndValidateTimelineSpec(compObj)
        else -> null
    }
}

internal fun validateV4DataTableSnapshot(surfaceObj: JsonObject): A2uiDataTableSpec? =
    validateV4ResearchSnapshot(surfaceObj) as? A2uiDataTableSpec

internal fun parseAndValidateSectionGroupSpec(
    obj: JsonObject,
    expectedType: String
): A2uiSectionGroupSpec? {
    if (!obj.keys.containsAll(V4_REQUIRED_GROUP_KEYS) || !V4_GROUP_KEYS.containsAll(obj.keys)) return null
    val compId = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (!isStrictComponentId(compId)) return null
    val typeStr = (obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (typeStr != expectedType) return null
    val title = parseStrictV4String(obj["title"], 1, 100) ?: return null

    val rawItems = obj["items"] as? JsonArray ?: return null
    if (rawItems.size !in 2..6) return null
    val items = mutableListOf<A2uiSectionItem>()
    val itemIds = linkedSetOf<String>()
    for (el in rawItems) {
        val itemObj = el as? JsonObject ?: return null
        if (!itemObj.keys.containsAll(V4_REQUIRED_SECTION_KEYS) || !V4_SECTION_KEYS.containsAll(itemObj.keys)) {
            return null
        }
        val itemId = (itemObj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictV4Key(itemId) || !itemIds.add(itemId)) return null
        val label = parseStrictV4String(itemObj["label"], 1, 48) ?: return null
        val body = parseStrictV4MultilineString(itemObj["body"], 1, 1200) ?: return null
        val points = if (itemObj.containsKey("points")) {
            val ptsArr = itemObj["points"] as? JsonArray ?: return null
            if (ptsArr.size > 4) return null
            ptsArr.map { ptEl ->
                parseStrictV4String(ptEl, 1, 120) ?: return null
            }
        } else {
            emptyList()
        }
        items.add(A2uiSectionItem(id = itemId, label = label, body = body, points = points))
    }

    val initialItemId = if (obj.containsKey("initialItemId")) {
        val rawInit = (obj["initialItemId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictV4Key(rawInit) || rawInit !in itemIds) return null
        rawInit
    } else {
        null
    }

    return A2uiSectionGroupSpec(
        id = compId,
        type = expectedType,
        title = title,
        items = items,
        initialItemId = initialItemId
    )
}

internal fun parseAndValidateTimelineSpec(obj: JsonObject): A2uiTimelineSpec? {
    if (obj.keys != V4_TIMELINE_KEYS) return null
    val compId = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (!isStrictComponentId(compId)) return null
    val typeStr = (obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (typeStr != "Timeline") return null
    val title = parseStrictV4String(obj["title"], 1, 100) ?: return null

    val rawItems = obj["items"] as? JsonArray ?: return null
    if (rawItems.size !in 3..12) return null
    val items = mutableListOf<A2uiTimelineMilestone>()
    val itemIds = hashSetOf<String>()
    for (el in rawItems) {
        val mObj = el as? JsonObject ?: return null
        if (!mObj.keys.containsAll(V4_REQUIRED_MILESTONE_KEYS) || !V4_MILESTONE_KEYS.containsAll(mObj.keys)) {
            return null
        }
        val mId = (mObj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictV4Key(mId) || !itemIds.add(mId)) return null
        val year = parseStrictIntInRange(mObj["year"], 1..9999) ?: return null
        val mTitle = parseStrictV4String(mObj["title"], 1, 100) ?: return null
        val summary = parseStrictV4String(mObj["summary"], 1, 240) ?: return null
        val repWork = if (mObj.containsKey("representativeWork")) {
            parseStrictV4String(mObj["representativeWork"], 1, 120) ?: return null
        } else {
            null
        }
        val rawRefs = mObj["sourceRefs"] as? JsonArray ?: return null
        if (rawRefs.size !in 1..3) return null
        val refs = mutableListOf<String>()
        val refSet = hashSetOf<String>()
        for (refEl in rawRefs) {
            val rStr = (refEl as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            if (!isStrictV4Key(rStr) || !refSet.add(rStr)) return null
            refs.add(rStr)
        }
        items.add(
            A2uiTimelineMilestone(
                id = mId,
                year = year,
                title = mTitle,
                summary = summary,
                sourceRefs = refs,
                representativeWork = repWork
            )
        )
    }

    val sortedItems = items
        .withIndex()
        .sortedWith(compareBy<IndexedValue<A2uiTimelineMilestone>> { it.value.year }.thenBy { it.index })
        .map { it.value }

    return A2uiTimelineSpec(
        id = compId,
        title = title,
        items = sortedItems
    )
}

internal fun parseAndValidateDataTableSpec(obj: JsonObject): A2uiDataTableSpec? {
    if (!obj.keys.containsAll(V4_REQUIRED_TABLE_KEYS) || !V4_TABLE_KEYS.containsAll(obj.keys)) return null
    val compId = (obj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (!isStrictComponentId(compId)) return null
    val typeStr = (obj["type"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
    if (typeStr != "DataTable") return null

    val title = parseStrictV4String(obj["title"], 1, 100) ?: return null
    val rawCols = obj["columns"] as? JsonArray ?: return null
    if (rawCols.size !in 1..8) return null

    val columns = mutableListOf<A2uiTableColumn>()
    val colIds = linkedSetOf<String>()
    for (el in rawCols) {
        val cObj = el as? JsonObject ?: return null
        if (!cObj.keys.containsAll(V4_REQUIRED_COLUMN_KEYS) || !V4_COLUMN_KEYS.containsAll(cObj.keys)) return null
        val cid = (cObj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictV4Key(cid) || !colIds.add(cid)) return null
        val label = parseStrictV4String(cObj["label"], 1, 48) ?: return null
        val numericPrim = cObj["numeric"] as? JsonPrimitive ?: return null
        if (numericPrim.isString) return null
        val numeric = numericPrim.booleanOrNull ?: return null
        val unit = if (cObj.containsKey("unit")) {
            parseStrictV4String(cObj["unit"], 1, 16) ?: return null
        } else {
            null
        }
        val highlightBest = if (cObj.containsKey("highlightBest")) {
            val hb = (cObj["highlightBest"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
            if (hb != "max" && hb != "min") return null
            if (!numeric) return null
            hb
        } else {
            null
        }
        columns.add(
            A2uiTableColumn(
                id = cid,
                label = label,
                numeric = numeric,
                unit = unit,
                highlightBest = highlightBest
            )
        )
    }

    val rawRows = obj["rows"] as? JsonArray ?: return null
    if (rawRows.size !in 1..20) return null

    val rows = mutableListOf<A2uiTableRow>()
    val rowIds = hashSetOf<String>()
    for (el in rawRows) {
        val rObj = el as? JsonObject ?: return null
        if (rObj.keys != V4_ROW_KEYS) return null
        val rid = (rObj["id"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (!isStrictV4Key(rid) || !rowIds.add(rid)) return null
        val cellsObj = rObj["cells"] as? JsonObject ?: return null
        if (cellsObj.keys != colIds) return null

        val parsedCells = linkedMapOf<String, A2uiTableCellValue>()
        for (col in columns) {
            val cellEl = cellsObj[col.id] ?: return null
            val parsedCell = when {
                cellEl is JsonNull -> A2uiTableCellValue.Empty
                col.numeric -> {
                    val (num, rawText) = parseStrictJsonNumber(cellEl) ?: return null
                    A2uiTableCellValue.NumberVal(value = num, rawText = rawText)
                }
                else -> {
                    val str = parseStrictV4String(cellEl, 1, 120) ?: return null
                    A2uiTableCellValue.TextVal(str)
                }
            }
            parsedCells[col.id] = parsedCell
        }
        rows.add(A2uiTableRow(id = rid, cells = parsedCells))
    }

    val defaultSort = if (obj.containsKey("defaultSort")) {
        val sObj = obj["defaultSort"] as? JsonObject ?: return null
        if (sObj.keys != V4_SORT_KEYS) return null
        val colId = (sObj["columnId"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (colId !in colIds) return null
        val dir = (sObj["direction"] as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull ?: return null
        if (dir != "asc" && dir != "desc") return null
        A2uiTableSortSpec(columnId = colId, direction = dir)
    } else {
        null
    }

    return A2uiDataTableSpec(
        id = compId,
        title = title,
        columns = columns,
        rows = rows,
        defaultSort = defaultSort
    )
}

internal fun sortDataTableRows(
    spec: A2uiDataTableSpec,
    sort: A2uiTableSortSpec?
): List<A2uiTableRow> {
    if (sort == null) return spec.rows
    val col = spec.columns.firstOrNull { it.id == sort.columnId } ?: return spec.rows
    val asc = sort.direction == "asc"
    return spec.rows
        .withIndex()
        .sortedWith { a, b ->
            val ca = a.value.cells[col.id] ?: A2uiTableCellValue.Empty
            val cb = b.value.cells[col.id] ?: A2uiTableCellValue.Empty
            val aEmpty = ca is A2uiTableCellValue.Empty
            val bEmpty = cb is A2uiTableCellValue.Empty
            when {
                aEmpty && bEmpty -> a.index.compareTo(b.index)
                aEmpty -> 1
                bEmpty -> -1
                ca is A2uiTableCellValue.NumberVal && cb is A2uiTableCellValue.NumberVal -> {
                    val cmp = ca.value.compareTo(cb.value)
                    if (cmp != 0) if (asc) cmp else -cmp else a.index.compareTo(b.index)
                }
                ca is A2uiTableCellValue.TextVal && cb is A2uiTableCellValue.TextVal -> {
                    val cmp = ca.value.compareTo(cb.value, ignoreCase = true)
                    if (cmp != 0) if (asc) cmp else -cmp else a.index.compareTo(b.index)
                }
                else -> a.index.compareTo(b.index)
            }
        }
        .map { it.value }
}

internal fun computeBestCellMap(spec: A2uiDataTableSpec): Map<String, Set<String>> {
    val result = linkedMapOf<String, Set<String>>()
    spec.columns.forEach { col ->
        if (!col.numeric || (col.highlightBest != "max" && col.highlightBest != "min")) return@forEach
        val entries = spec.rows.mapNotNull { row ->
            val cell = row.cells[col.id] as? A2uiTableCellValue.NumberVal ?: return@mapNotNull null
            row.id to cell.value
        }
        if (entries.isEmpty()) return@forEach
        val bestVal = if (col.highlightBest == "max") {
            entries.maxOf { it.second }
        } else {
            entries.minOf { it.second }
        }
        result[col.id] = entries.filter { it.second == bestVal }.map { it.first }.toSet()
    }
    return result
}

internal fun formatTableNumber(rawText: String, value: Double): String {
    if (rawText.isNotBlank() && !rawText.contains('e', ignoreCase = true)) {
        return rawText
    }
    if (value.isFinite() && floor(value) == value && kotlin.math.abs(value) < 1e12) {
        return value.toLong().toString()
    }
    return String.format(java.util.Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

@Composable
internal fun RenderNativeDataTableCard(
    spec: A2uiDataTableSpec,
    canFollowUp: Boolean = false,
    onFollowUpRows: ((rowIds: List<String>, previewLabel: String) -> Unit)? = null
) {
    var activeSort by remember(spec) { mutableStateOf(spec.defaultSort) }
    var selectedRowIds by remember(spec) { mutableStateOf<List<String>>(emptyList()) }
    var showFullscreen by remember(spec) { mutableStateOf(false) }
    var isExporting by remember(spec) { mutableStateOf(false) }

    val sortedRows = remember(spec, activeSort) { sortDataTableRows(spec, activeSort) }
    val bestCellMap = remember(spec) { computeBestCellMap(spec) }
    val firstTextColId = remember(spec) {
        spec.columns.firstOrNull { !it.numeric }?.id ?: spec.columns.firstOrNull()?.id
    }

    val palette = LocalZhixuColors.current
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val captureLayer = rememberGraphicsLayer()

    val exportSubtitle = remember(spec) {
        val colSummary = spec.columns.joinToString(" · ") { c ->
            if (!c.unit.isNullOrBlank()) "${c.label}（${c.unit}）" else c.label
        }
        "${spec.rows.size} 行 · $colSummary"
    }

    fun triggerSharePng() {
        if (isExporting) return
        isExporting = true
        scope.launch {
            runCatching {
                val bmp = captureLayer.toImageBitmap().asAndroidBitmap()
                saveAndShareVisualPng(
                    context = context,
                    title = spec.title,
                    subtitle = exportSubtitle,
                    rawBitmap = bmp,
                    density = density.density,
                    isDark = palette.isDark
                )
            }
            isExporting = false
        }
    }

    fun cycleColumnSort(col: A2uiTableColumn) {
        val current = activeSort
        val defaultDir = if (col.numeric) "desc" else "asc"
        val oppositeDir = if (defaultDir == "desc") "asc" else "desc"
        activeSort = when {
            current == null || current.columnId != col.id -> A2uiTableSortSpec(col.id, defaultDir)
            current.direction == defaultDir -> A2uiTableSortSpec(col.id, oppositeDir)
            else -> null
        }
    }

    fun toggleRowSelection(rowId: String) {
        selectedRowIds = if (rowId in selectedRowIds) {
            selectedRowIds - rowId
        } else if (selectedRowIds.size < 5) {
            selectedRowIds + rowId
        } else {
            selectedRowIds
        }
    }

    fun rowDisplayName(row: A2uiTableRow): String {
        val cell = firstTextColId?.let { row.cells[it] }
        return when (cell) {
            is A2uiTableCellValue.TextVal -> cell.value
            is A2uiTableCellValue.NumberVal -> formatTableNumber(cell.rawText, cell.value)
            else -> row.id
        }
    }

    @Composable
    fun TableGridContent(isFullscreen: Boolean) {
        val checkColWidth: Dp = if (canFollowUp) 34.dp else 0.dp
        val colWidths = remember(spec, isFullscreen) {
            spec.columns.mapIndexed { idx, col ->
                when {
                    idx == 0 && !col.numeric -> if (isFullscreen) 138.dp else 112.dp
                    !col.numeric -> if (isFullscreen) 128.dp else 108.dp
                    else -> if (isFullscreen) 108.dp else 94.dp
                }
            }
        }
        val totalWidth: Dp = checkColWidth + colWidths.fold(0.dp) { acc, w -> acc + w } + 16.dp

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
                .clip(RoundedCornerShape(10.dp))
                .background(ZhixuColors.PaperBg)
                .horizontalScroll(rememberScrollState())
        ) {
            Column(
                modifier = captureModifier
                    .width(totalWidth)
                    .background(ZhixuColors.PaperBg)
            ) {
                // Header row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ZhixuColors.PanelBg)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (canFollowUp) {
                        Box(modifier = Modifier.width(checkColWidth))
                    }
                    spec.columns.forEachIndexed { idx, col ->
                        val isSorted = activeSort?.columnId == col.id
                        val sortDir = if (isSorted) activeSort?.direction else null
                        Row(
                            modifier = Modifier
                                .width(colWidths[idx])
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(role = Role.Button) { cycleColumnSort(col) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            horizontalArrangement = if (col.numeric) Arrangement.End else Arrangement.Start,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                horizontalAlignment = if (col.numeric) Alignment.End else Alignment.Start,
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Text(
                                    text = col.label,
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSorted) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!col.unit.isNullOrBlank()) {
                                    Text(
                                        text = col.unit,
                                        fontSize = 10.sp,
                                        color = ZhixuColors.InkMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(Modifier.width(3.dp))
                            Icon(
                                imageVector = when (sortDir) {
                                    "asc" -> Lucide.ArrowUp
                                    "desc" -> Lucide.ArrowDown
                                    else -> Lucide.ArrowUpDown
                                },
                                contentDescription = "按${col.label}排序",
                                tint = if (isSorted) ZhixuColors.CinnabarRed else ZhixuColors.InkSubtle,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                ZhixuHairline()

                // Data rows
                sortedRows.forEachIndexed { rIdx, row ->
                    val isSelected = row.id in selectedRowIds
                    val bestSetForRowCols = remember(row.id, bestCellMap) { bestCellMap }
                    val rowBg = when {
                        isSelected -> ZhixuColors.RedWash.copy(alpha = 0.65f)
                        rIdx % 2 == 1 -> ZhixuColors.SheetWhite.copy(alpha = 0.55f)
                        else -> ZhixuColors.PaperBg
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(rowBg)
                            .then(
                                if (canFollowUp) {
                                    Modifier.clickable { toggleRowSelection(row.id) }
                                } else {
                                    Modifier
                                }
                            )
                            .padding(horizontal = 8.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (canFollowUp) {
                            Box(
                                modifier = Modifier.width(checkColWidth),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(5.dp),
                                    color = if (isSelected) ZhixuColors.CinnabarRed else ZhixuColors.SheetWhite,
                                    border = BorderStroke(
                                        1.dp,
                                        if (isSelected) ZhixuColors.CinnabarRed else ZhixuColors.ButtonBorder
                                    ),
                                    modifier = Modifier.size(17.dp)
                                ) {
                                    if (isSelected) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Lucide.Check,
                                                contentDescription = "已选中",
                                                tint = androidx.compose.ui.graphics.Color.White,
                                                modifier = Modifier.size(11.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        spec.columns.forEachIndexed { cIdx, col ->
                            val cell = row.cells[col.id] ?: A2uiTableCellValue.Empty
                            val isBest = row.id in bestSetForRowCols[col.id].orEmpty()
                            val cellText = when (cell) {
                                is A2uiTableCellValue.NumberVal -> formatTableNumber(cell.rawText, cell.value)
                                is A2uiTableCellValue.TextVal -> cell.value
                                A2uiTableCellValue.Empty -> "—"
                            }
                            Box(
                                modifier = Modifier
                                    .width(colWidths[cIdx])
                                    .padding(horizontal = 4.dp)
                                    .then(
                                        if (isBest) {
                                            Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(ZhixuColors.LiveGreenWash)
                                                .semantics { contentDescription = "$cellText（本表最优）" }
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .padding(horizontal = 4.dp, vertical = 3.dp),
                                contentAlignment = if (col.numeric) Alignment.CenterEnd else Alignment.CenterStart
                            ) {
                                Text(
                                    text = cellText,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = when {
                                        isBest -> FontWeight.Bold
                                        cIdx == 0 -> FontWeight.SemiBold
                                        else -> FontWeight.Normal
                                    },
                                    color = when {
                                        cell is A2uiTableCellValue.Empty -> ZhixuColors.InkSubtle
                                        isBest -> ZhixuColors.LiveGreen
                                        else -> ZhixuColors.InkPrimary
                                    },
                                    textAlign = if (col.numeric) TextAlign.End else TextAlign.Start,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                    if (rIdx < sortedRows.lastIndex) {
                        ZhixuHairline()
                    }
                }
            }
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = spec.title,
                    fontFamily = ZhixuSerif,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZhixuColors.InkPrimary,
                    modifier = Modifier.weight(1f)
                )
                VisualCardActionButtons(
                    isExporting = isExporting,
                    onExpand = { showFullscreen = true },
                    onSharePng = ::triggerSharePng
                )
            }

            TableGridContent(isFullscreen = false)

            if (bestCellMap.isNotEmpty() || canFollowUp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val bestSuffix = if (bestCellMap.isNotEmpty()) " · 绿色为本表最优" else ""
                    val bestPrefix = if (bestCellMap.isNotEmpty()) "绿色加粗" else ""
                    val hint = when {
                        canFollowUp && selectedRowIds.isNotEmpty() ->
                            "已选 ${selectedRowIds.size}/5 行" + if (bestPrefix.isNotEmpty()) " · ${bestPrefix}为本表最优" else ""
                        canFollowUp ->
                            "点击行最多选 5 项追问$bestSuffix"
                        else ->
                            "绿色加粗标注为本表最优 · 点击列头可排序"
                    }
                    Text(
                        text = hint,
                        fontSize = 11.sp,
                        color = ZhixuColors.InkMuted,
                        modifier = Modifier.weight(1f)
                    )
                    if (canFollowUp && selectedRowIds.isNotEmpty() && onFollowUpRows != null) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ZhixuLightButton(
                                onClick = { selectedRowIds = emptyList() },
                                softBackground = true,
                                chromeHeight = 30.dp,
                                contentPadding = PaddingValues(horizontal = 8.dp)
                            ) {
                                Text("清空", fontSize = 11.5.sp)
                            }
                            ZhixuPrimaryButton(
                                onClick = {
                                    val chosenNames = spec.rows
                                        .filter { it.id in selectedRowIds }
                                        .map(::rowDisplayName)
                                    val label = "${spec.title} · ${chosenNames.joinToString("、")}"
                                    onFollowUpRows(selectedRowIds, label)
                                },
                                chromeHeight = 30.dp,
                                contentPadding = PaddingValues(horizontal = 10.dp)
                            ) {
                                Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(12.dp))
                                Text("追问选中行", fontSize = 11.5.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFullscreen) {
        VisualCardFullscreenDialog(
            title = spec.title,
            subtitle = exportSubtitle,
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
                    TableGridContent(isFullscreen = true)
                }
            }
        }
    }
}

@Composable
private fun SectionPointsList(points: List<String>) {
    if (points.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        points.forEach { pt ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .padding(top = 7.dp)
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(ZhixuColors.CinnabarRed)
                )
                Text(
                    text = pt,
                    fontSize = 12.5.sp,
                    lineHeight = 19.sp,
                    color = ZhixuColors.InkPrimary
                )
            }
        }
    }
}

@Composable
internal fun RenderNativeTabsCard(spec: A2uiSectionGroupSpec) {
    var activeTabId by remember(spec) {
        mutableStateOf(spec.initialItemId ?: spec.items.firstOrNull()?.id.orEmpty())
    }
    val activeItem = spec.items.firstOrNull { it.id == activeTabId } ?: spec.items.firstOrNull() ?: return

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = ZhixuColors.SheetWhite,
        border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = spec.title,
                fontFamily = ZhixuSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = ZhixuColors.InkPrimary
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                spec.items.forEach { item ->
                    val selected = item.id == activeItem.id
                    Surface(
                        shape = CircleShape,
                        color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                        border = BorderStroke(
                            0.7.dp,
                            if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                        ),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable(role = Role.Tab) { activeTabId = item.id }
                    ) {
                        Text(
                            text = item.label,
                            fontSize = 12.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ZhixuColors.PaperBg,
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AgentMarkdownContent(
                        markdown = activeItem.body,
                        baseTextStyle = TextStyle(
                            fontSize = 13.5.sp,
                            lineHeight = 21.sp,
                            color = ZhixuColors.InkPrimary
                        ),
                        allowExternalLinks = false
                    )
                    SectionPointsList(activeItem.points)
                }
            }
        }
    }
}

@Composable
internal fun RenderNativeAccordionCard(spec: A2uiSectionGroupSpec) {
    var expandedIds by remember(spec) {
        mutableStateOf(setOfNotNull(spec.initialItemId))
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = spec.title,
                fontFamily = ZhixuSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = ZhixuColors.InkPrimary
            )

            spec.items.forEachIndexed { idx, item ->
                val expanded = item.id in expandedIds
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (expanded) ZhixuColors.PaperBg else ZhixuColors.PanelBg.copy(alpha = 0.55f),
                    border = BorderStroke(
                        0.6.dp,
                        if (expanded) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(11.dp))
                                .clickable(role = Role.Button) {
                                    expandedIds = if (expanded) expandedIds - item.id else expandedIds + item.id
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                                    .background(if (expanded) ZhixuColors.RedWash else ZhixuColors.SheetWhite),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${idx + 1}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (expanded) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                                )
                            }
                            Text(
                                text = item.label,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = if (expanded) Lucide.ChevronUp else Lucide.ChevronDown,
                                contentDescription = if (expanded) "收起" else "展开",
                                tint = ZhixuColors.InkMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        AnimatedVisibility(visible = expanded) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ZhixuHairline()
                                AgentMarkdownContent(
                                    markdown = item.body,
                                    baseTextStyle = TextStyle(
                                        fontSize = 13.5.sp,
                                        lineHeight = 21.sp,
                                        color = ZhixuColors.InkPrimary
                                    ),
                                    allowExternalLinks = false
                                )
                                SectionPointsList(item.points)
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RenderNativeTimelineCard(
    spec: A2uiTimelineSpec,
    webSources: List<AgentWebSourceItem> = emptyList(),
    onOpenUrl: ((String) -> Unit)? = null
) {
    val context = LocalContext.current
    val webSourcesById = remember(webSources) {
        webSources.associateBy { it.id }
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
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = spec.title,
                fontFamily = ZhixuSerif,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = ZhixuColors.InkPrimary
            )

            Column(modifier = Modifier.fillMaxWidth()) {
                spec.items.forEachIndexed { idx, item ->
                    val isLast = idx == spec.items.lastIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.width(46.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(0.7.dp, ZhixuColors.RedWashBorder)
                            ) {
                                Text(
                                    text = item.year.toString(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZhixuColors.CinnabarRed,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                            if (!isLast) {
                                Box(
                                    modifier = Modifier
                                        .width(1.2.dp)
                                        .fillMaxHeight()
                                        .padding(top = 4.dp, bottom = 2.dp)
                                        .background(ZhixuColors.Hairline)
                                )
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(11.dp),
                            color = ZhixuColors.PaperBg,
                            border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                            modifier = Modifier
                                .weight(1f)
                                .padding(bottom = if (isLast) 0.dp else 10.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = item.title,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ZhixuColors.InkPrimary
                                )
                                if (!item.representativeWork.isNullOrBlank()) {
                                    Text(
                                        text = "代表工作：${item.representativeWork}",
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ZhixuColors.CinnabarRed
                                    )
                                }
                                Text(
                                    text = item.summary,
                                    fontSize = 12.5.sp,
                                    lineHeight = 18.sp,
                                    color = ZhixuColors.InkPrimary
                                )
                                val badges = resolveTimelineSourceBadges(item.sourceRefs, webSourcesById)
                                if (badges.isNotEmpty()) {
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        badges.forEach { badge ->
                                            val url = badge.url
                                            if (url != null) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = ZhixuColors.RedWash,
                                                    border = BorderStroke(0.6.dp, ZhixuColors.RedWashBorder),
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .clickable {
                                                            if (url.startsWith("http://") || url.startsWith("https://")) {
                                                                if (onOpenUrl != null) {
                                                                    onOpenUrl(url)
                                                                } else {
                                                                    runCatching {
                                                                        context.startActivity(
                                                                            Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Icon(
                                                            imageVector = Lucide.ExternalLink,
                                                            contentDescription = null,
                                                            tint = ZhixuColors.CinnabarRed,
                                                            modifier = Modifier.size(10.dp)
                                                        )
                                                        Text(
                                                            text = badge.label,
                                                            fontSize = 10.5.sp,
                                                            fontWeight = FontWeight.Medium,
                                                            color = ZhixuColors.CinnabarRed,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(5.dp),
                                                    color = ZhixuColors.PanelBg,
                                                    border = BorderStroke(0.5.dp, ZhixuColors.Hairline)
                                                ) {
                                                    Text(
                                                        text = badge.label,
                                                        fontSize = 10.sp,
                                                        color = ZhixuColors.InkMuted,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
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
}
