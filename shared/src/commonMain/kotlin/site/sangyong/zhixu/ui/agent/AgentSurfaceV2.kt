package site.sangyong.zhixu.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Lucide
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import site.sangyong.zhixu.core.platform.VisualCardFullscreenDialog
import site.sangyong.zhixu.core.platform.rememberVisualPngSharer
import site.sangyong.zhixu.core.theme.LightZhixuPalette
import site.sangyong.zhixu.core.theme.LocalZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuPalette
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.util.containsDisallowedUnicodeControl
import site.sangyong.zhixu.core.util.formatFixed2Trimmed
import site.sangyong.zhixu.core.util.formatScientific2
import site.sangyong.zhixu.core.util.unicodeCodePointLength as kmpUnicodeCodePointLength
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

data class A2uiOption(
    val value: String,
    val label: String,
    val description: String? = null
)

sealed interface A2uiFormFieldSpec {
    val id: String
    val name: String
    val label: String

    data class CheckboxGroup(
        override val id: String,
        override val name: String,
        override val label: String,
        val options: List<A2uiOption>,
        val minSelect: Int,
        val maxSelect: Int,
        val defaultValues: List<String>
    ) : A2uiFormFieldSpec

    data class RadioGroup(
        override val id: String,
        override val name: String,
        override val label: String,
        val options: List<A2uiOption>,
        val defaultValue: String?
    ) : A2uiFormFieldSpec

    data class TextInput(
        override val id: String,
        override val name: String,
        override val label: String,
        val placeholder: String?,
        val maxLength: Int,
        val required: Boolean,
        val defaultValue: String?
    ) : A2uiFormFieldSpec
}

data class A2uiSubmittedState(
    val acceptedTaskId: String,
    val componentId: String,
    val action: String,
    val values: Map<String, JsonElement>
)

data class FormValidationResult(
    val isValid: Boolean,
    val normalizedValues: JsonObject,
    val fieldErrors: Map<String, String>,
    val previewInstruction: String
)

data class A2uiChartSeries(
    val name: String,
    val values: List<Double>,
    val tone: String
)

data class A2uiChartSpec(
    val chartType: String,
    val title: String,
    val xLabels: List<String>,
    val series: List<A2uiChartSeries>,
    val unit: String,
    val showValues: Boolean
)

data class ChartScale(
    val minVal: Double,
    val maxVal: Double,
    val zeroRatioFromTop: Float
)

fun containsDisallowedControlChar(text: String): Boolean =
    containsDisallowedUnicodeControl(text, allowNewline = false)

fun unicodeCodePointLength(text: String): Int =
    kmpUnicodeCodePointLength(text)

fun parseSubmittedState(dataModel: JsonObject): A2uiSubmittedState? {
    val sub = dataModel["submitted"] as? JsonObject ?: return null
    val acceptedTaskId = sub["acceptedTaskId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    val componentId = sub["componentId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    val action = sub["action"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    val values = sub["values"] as? JsonObject ?: return null
    return A2uiSubmittedState(
        acceptedTaskId = acceptedTaskId,
        componentId = componentId,
        action = action,
        values = values
    )
}

private fun parseOptions(raw: JsonElement?): List<A2uiOption> {
    val arr = raw as? JsonArray ?: return emptyList()
    val seenValues = hashSetOf<String>()
    return arr.mapNotNull { item ->
        val obj = item as? JsonObject ?: return@mapNotNull null
        val value = (obj["value"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val label = (obj["label"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
        if (!seenValues.add(value)) return@mapNotNull null
        val desc = (obj["description"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
        A2uiOption(value = value, label = label, description = desc)
    }
}

fun parseFormFieldSpec(node: A2uiComponentNode): A2uiFormFieldSpec? {
    val props = node.props
    val name = (props["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
    val label = (props["label"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return null
    return when (node.type) {
        "CheckboxGroup" -> {
            val options = parseOptions(props["options"])
            if (options.size < 2) return null
            val validValues = options.map { it.value }.toSet()
            val maxSelect = ((props["maxSelect"] as? JsonPrimitive)?.intOrNull ?: options.size)
                .coerceIn(1, options.size)
            val minSelect = ((props["minSelect"] as? JsonPrimitive)?.intOrNull ?: 0)
                .coerceIn(0, maxSelect)
            val defaults = (props["defaultValues"] as? JsonArray).orEmpty()
                .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                .filter { it in validValues }
                .distinct()
                .take(maxSelect)
            A2uiFormFieldSpec.CheckboxGroup(
                id = node.id,
                name = name,
                label = label,
                options = options,
                minSelect = minSelect,
                maxSelect = maxSelect,
                defaultValues = defaults
            )
        }

        "RadioGroup" -> {
            val options = parseOptions(props["options"])
            if (options.size < 2) return null
            val validValues = options.map { it.value }.toSet()
            val defaultValue = (props["defaultValue"] as? JsonPrimitive)?.contentOrNull
                ?.takeIf { it in validValues }
            A2uiFormFieldSpec.RadioGroup(
                id = node.id,
                name = name,
                label = label,
                options = options,
                defaultValue = defaultValue
            )
        }

        "TextInput" -> {
            val maxLength = ((props["maxLength"] as? JsonPrimitive)?.intOrNull ?: 200).coerceIn(1, 200)
            val required = (props["required"] as? JsonPrimitive)?.booleanOrNull == true
            val placeholder = (props["placeholder"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
            val rawDefault = (props["defaultValue"] as? JsonPrimitive)?.contentOrNull
            val safeDefault = rawDefault?.takeIf {
                !containsDisallowedControlChar(it) && unicodeCodePointLength(it.trim()) <= maxLength
            }?.trim()
            A2uiFormFieldSpec.TextInput(
                id = node.id,
                name = name,
                label = label,
                placeholder = placeholder,
                maxLength = maxLength,
                required = required,
                defaultValue = safeDefault
            )
        }

        else -> null
    }
}

fun extractFormFields(components: List<A2uiComponentNode>, depth: Int = 0): List<A2uiFormFieldSpec> {
    if (depth > 4) return emptyList()
    val fields = mutableListOf<A2uiFormFieldSpec>()
    components.forEach { node ->
        parseFormFieldSpec(node)?.let { fields.add(it) }
        val children = node.props["children"] as? JsonArray
        if (children != null && depth < 4) {
            val childNodes = children.mapIndexedNotNull { idx, el ->
                val obj = el as? JsonObject ?: return@mapIndexedNotNull null
                val type = obj["type"]?.jsonPrimitive?.contentOrNull
                    ?: obj["component"]?.jsonPrimitive?.contentOrNull
                    ?: return@mapIndexedNotNull null
                val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: "${node.id}_$idx"
                val props = (obj["props"] as? JsonObject) ?: obj
                A2uiComponentNode(id = id, type = type, props = props)
            }
            fields.addAll(extractFormFields(childNodes, depth + 1))
        }
    }
    return fields
}

fun initialFormValues(
    fields: List<A2uiFormFieldSpec>,
    submitted: A2uiSubmittedState?,
    isInteractive: Boolean
): Map<String, Any> {
    if (submitted != null) {
        return buildMap {
            fields.forEach { field ->
                val raw = submitted.values[field.name]
                when (field) {
                    is A2uiFormFieldSpec.CheckboxGroup -> {
                        val validSet = field.options.map { it.value }.toSet()
                        val list = (raw as? JsonArray).orEmpty()
                            .mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                            .filter { it in validSet }
                            .distinct()
                        put(field.name, list)
                    }
                    is A2uiFormFieldSpec.RadioGroup -> {
                        val v = (raw as? JsonPrimitive)?.contentOrNull.orEmpty()
                        if (v.isNotBlank()) put(field.name, v)
                    }
                    is A2uiFormFieldSpec.TextInput -> {
                        val text = (raw as? JsonPrimitive)?.contentOrNull.orEmpty()
                        put(field.name, text)
                    }
                }
            }
        }
    }
    if (!isInteractive) {
        // Historical skipped forms render title & options read-only without treating defaults as submitted answers.
        return emptyMap()
    }
    return buildMap {
        fields.forEach { field ->
            when (field) {
                is A2uiFormFieldSpec.CheckboxGroup -> {
                    if (field.defaultValues.isNotEmpty()) put(field.name, field.defaultValues)
                }
                is A2uiFormFieldSpec.RadioGroup -> {
                    field.defaultValue?.let { put(field.name, it) }
                }
                is A2uiFormFieldSpec.TextInput -> {
                    put(field.name, field.defaultValue ?: "")
                }
            }
        }
    }
}

fun validateFormValues(
    fields: List<A2uiFormFieldSpec>,
    collectFields: List<String>,
    draftValues: Map<String, Any>
): FormValidationResult {
    val fieldMap = fields.associateBy { it.name }
    val targetNames = if (collectFields.isNotEmpty()) collectFields else fields.map { it.name }
    val errors = linkedMapOf<String, String>()
    val normalized = linkedMapOf<String, JsonElement>()
    val summaryParts = mutableListOf<String>()

    for (name in targetNames) {
        val field = fieldMap[name]
        if (field == null) {
            errors[name] = "缺少表单字段"
            continue
        }
        when (field) {
            is A2uiFormFieldSpec.CheckboxGroup -> {
                val rawList = (draftValues[name] as? List<*>)
                    ?.filterIsInstance<String>()
                    .orEmpty()
                val validValues = field.options.map { it.value }.toSet()
                val selectedSet = rawList.filter { it in validValues }.toSet()
                val orderedSelected = field.options.map { it.value }.filter { it in selectedSet }
                if (orderedSelected.size < field.minSelect) {
                    errors[name] = "至少选择 ${field.minSelect} 项"
                } else if (orderedSelected.size > field.maxSelect) {
                    errors[name] = "最多选择 ${field.maxSelect} 项"
                }
                normalized[name] = JsonArray(orderedSelected.map(::JsonPrimitive))
                if (orderedSelected.isNotEmpty()) {
                    val labels = field.options.filter { it.value in selectedSet }.map { it.label }
                    summaryParts.add("${field.label}：${labels.joinToString("、")}")
                }
            }

            is A2uiFormFieldSpec.RadioGroup -> {
                val chosen = (draftValues[name] as? String).orEmpty()
                val opt = field.options.firstOrNull { it.value == chosen }
                if (opt == null) {
                    errors[name] = "请选择${field.label}"
                } else {
                    normalized[name] = JsonPrimitive(opt.value)
                    summaryParts.add("${field.label}：${opt.label}")
                }
            }

            is A2uiFormFieldSpec.TextInput -> {
                val rawText = (draftValues[name] as? String).orEmpty()
                if (containsDisallowedControlChar(rawText)) {
                    errors[name] = "不能包含换行、制表符或控制字符"
                    normalized[name] = JsonPrimitive("")
                } else {
                    val trimmed = rawText.trim()
                    val cpLen = unicodeCodePointLength(trimmed)
                    if (cpLen > field.maxLength) {
                        errors[name] = "最多输入 ${field.maxLength} 个字符"
                    } else if (field.required && trimmed.isEmpty()) {
                        errors[name] = "请填写${field.label}"
                    }
                    normalized[name] = JsonPrimitive(trimmed)
                    if (trimmed.isNotEmpty()) {
                        summaryParts.add("${field.label}：$trimmed")
                    }
                }
            }
        }
    }

    val preview = if (summaryParts.isNotEmpty()) "${summaryParts.joinToString("。")}。" else ""
    return FormValidationResult(
        isValid = errors.isEmpty(),
        normalizedValues = JsonObject(normalized),
        fieldErrors = errors,
        previewInstruction = preview
    )
}

fun parseChartSpec(props: JsonObject): A2uiChartSpec? {
    val chartType = (props["chartType"] as? JsonPrimitive)?.contentOrNull ?: return null
    if (chartType != "bar" && chartType != "line") return null
    val title = (props["title"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val xLabels = (props["xLabels"] as? JsonArray)?.mapNotNull {
        (it as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { s -> s.isNotBlank() }
    }.orEmpty()
    if (xLabels.isEmpty() || xLabels.size > 20 || xLabels.distinct().size != xLabels.size) return null

    val rawSeries = props["series"] as? JsonArray ?: return null
    if (rawSeries.isEmpty() || rawSeries.size > 3) return null
    val series = mutableListOf<A2uiChartSeries>()
    for (el in rawSeries) {
        val obj = el as? JsonObject ?: return null
        val name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val rawValues = obj["values"] as? JsonArray ?: return null
        if (rawValues.size != xLabels.size) return null
        val nums = mutableListOf<Double>()
        for (vEl in rawValues) {
            val d = (vEl as? JsonPrimitive)?.doubleOrNull ?: return null
            if (!d.isFinite() || abs(d) > 1e100) return null
            nums.add(d)
        }
        val tone = (obj["tone"] as? JsonPrimitive)?.contentOrNull
            ?.takeIf { it in setOf("accent", "green", "neutral") }
            ?: "accent"
        series.add(A2uiChartSeries(name = name, values = nums, tone = tone))
    }

    val unit = (props["unit"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    val showValues = (props["showValues"] as? JsonPrimitive)?.booleanOrNull == true
    return A2uiChartSpec(
        chartType = chartType,
        title = title,
        xLabels = xLabels,
        series = series,
        unit = unit,
        showValues = showValues
    )
}

private fun niceAxisMax(rawMax: Double): Double {
    if (!rawMax.isFinite() || rawMax <= 0.0) return 1.0
    val target = rawMax * 1.08
    val exp = floor(log10(target))
    val mag = 10.0.pow(exp)
    val norm = target / mag
    val niceNorm = when {
        norm <= 1.0 -> 1.0
        norm <= 1.2 -> 1.2
        norm <= 1.5 -> 1.5
        norm <= 2.0 -> 2.0
        norm <= 2.5 -> 2.5
        norm <= 3.0 -> 3.0
        norm <= 4.0 -> 4.0
        norm <= 5.0 -> 5.0
        norm <= 6.0 -> 6.0
        norm <= 8.0 -> 8.0
        else -> 10.0
    }
    return niceNorm * mag
}

fun computeChartScale(chartType: String, series: List<A2uiChartSeries>): ChartScale {
    val allVals = series.flatMap { it.values }
    val rawMin = allVals.minOrNull() ?: 0.0
    val rawMax = allVals.maxOrNull() ?: 0.0

    var minVal: Double
    var maxVal: Double
    if (rawMin == 0.0 && rawMax == 0.0) {
        minVal = 0.0
        maxVal = 1.0
    } else if (rawMin >= 0.0) {
        if (chartType == "bar" || rawMin == rawMax) {
            minVal = 0.0
            maxVal = if (rawMax == 0.0) 1.0 else niceAxisMax(rawMax)
        } else {
            val span = (rawMax - rawMin).coerceAtLeast(1e-9)
            minVal = (rawMin - span * 0.15).let { if (it < 0.0) 0.0 else it }
            maxVal = rawMax + span * 0.15
        }
    } else if (rawMax <= 0.0) {
        minVal = rawMin * 1.15
        maxVal = 0.0
    } else {
        val span = (rawMax - rawMin).coerceAtLeast(1e-9)
        minVal = rawMin - span * 0.12
        maxVal = rawMax + span * 0.12
    }

    if (maxVal <= minVal) {
        maxVal = minVal + 1.0
    }
    val zeroRatio = ((maxVal - 0.0) / (maxVal - minVal)).toFloat().coerceIn(0f, 1f)
    return ChartScale(minVal = minVal, maxVal = maxVal, zeroRatioFromTop = zeroRatio)
}

fun formatChartValue(value: Double, unit: String): String {
    val normalized = if (abs(value) < 1e-12) 0.0 else value
    val numStr = when {
        abs(normalized) >= 1e6 -> formatScientific2(normalized)
        abs(normalized - normalized.roundToInt().toDouble()) < 1e-6 -> normalized.roundToInt().toString()
        else -> formatFixed2Trimmed(normalized)
    }
    return if (unit.isNotBlank()) "$numStr$unit" else numStr
}

fun buildChartAccessibilitySummary(spec: A2uiChartSpec): String {
    val parts = spec.xLabels.mapIndexed { idx, xLabel ->
        val vals = spec.series.joinToString("，") { s ->
            "${s.name} ${formatChartValue(s.values[idx], spec.unit)}"
        }
        "$xLabel：$vals"
    }
    return "${spec.title}。${parts.joinToString("；")}"
}

@Composable
fun RenderCheckboxGroupNode(
    spec: A2uiFormFieldSpec.CheckboxGroup,
    selectedValues: List<String>,
    enabled: Boolean,
    errorText: String?,
    onToggle: (String) -> Unit
) {
    val selectedSet = selectedValues.toSet()
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZhixuColors.InkPrimary
            )
            val countHint = buildString {
                append("已选 ${selectedSet.size} / ${spec.maxSelect}")
                if (enabled && spec.minSelect > 0 && selectedSet.size < spec.minSelect) {
                    append("（至少 ${spec.minSelect} 项）")
                }
            }
            Text(
                text = countHint,
                fontSize = 11.5.sp,
                color = if (errorText != null) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
            )
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            spec.options.forEach { option ->
                val checked = option.value in selectedSet
                val canTap = enabled && (checked || selectedSet.size < spec.maxSelect)
                val bg = when {
                    checked && enabled -> ZhixuColors.RedWash
                    checked -> ZhixuColors.RedWash.copy(alpha = 0.55f)
                    enabled -> ZhixuColors.PanelBg.copy(alpha = 0.72f)
                    else -> ZhixuColors.PanelBg.copy(alpha = 0.45f)
                }
                val border = when {
                    checked && enabled -> ZhixuColors.CinnabarRed.copy(alpha = 0.65f)
                    checked -> ZhixuColors.RedWashBorder
                    else -> ZhixuColors.Hairline
                }
                val titleColor = if (enabled || checked) ZhixuColors.InkPrimary else ZhixuColors.InkMuted

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(0.8.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = canTap, role = Role.Checkbox) { onToggle(option.value) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(
                                    if (checked) {
                                        if (enabled) ZhixuColors.CinnabarRed else ZhixuColors.CinnabarRed.copy(alpha = 0.65f)
                                    } else {
                                        ZhixuColors.SheetWhite
                                    }
                                )
                                .border(
                                    1.dp,
                                    if (checked) Color.Transparent else ZhixuColors.ButtonBorder,
                                    RoundedCornerShape(5.dp)
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (checked) {
                                Icon(
                                    Lucide.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(12.dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = option.label,
                                fontSize = 13.5.sp,
                                fontWeight = if (checked) FontWeight.SemiBold else FontWeight.Medium,
                                color = titleColor
                            )
                            if (!option.description.isNullOrBlank()) {
                                Text(
                                    text = option.description,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = ZhixuColors.InkMuted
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
fun RenderRadioGroupNode(
    spec: A2uiFormFieldSpec.RadioGroup,
    selectedValue: String,
    enabled: Boolean,
    onSelect: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = spec.label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZhixuColors.InkPrimary
            )
            if (enabled) {
                Text(
                    text = if (selectedValue.isBlank()) "必选" else "单选",
                    fontSize = 11.5.sp,
                    color = if (selectedValue.isBlank()) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                )
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            spec.options.forEach { option ->
                val selected = option.value == selectedValue
                val bg = when {
                    selected && enabled -> ZhixuColors.RedWash
                    selected -> ZhixuColors.RedWash.copy(alpha = 0.55f)
                    enabled -> ZhixuColors.PanelBg.copy(alpha = 0.72f)
                    else -> ZhixuColors.PanelBg.copy(alpha = 0.45f)
                }
                val border = when {
                    selected && enabled -> ZhixuColors.CinnabarRed.copy(alpha = 0.65f)
                    selected -> ZhixuColors.RedWashBorder
                    else -> ZhixuColors.Hairline
                }
                val titleColor = if (enabled || selected) ZhixuColors.InkPrimary else ZhixuColors.InkMuted

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bg,
                    border = BorderStroke(0.8.dp, border),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = enabled, role = Role.RadioButton) { onSelect(option.value) }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(ZhixuColors.SheetWhite)
                                .border(
                                    width = if (selected) 5.dp else 1.2.dp,
                                    color = when {
                                        selected && enabled -> ZhixuColors.CinnabarRed
                                        selected -> ZhixuColors.CinnabarRed.copy(alpha = 0.65f)
                                        else -> ZhixuColors.ButtonBorder
                                    },
                                    shape = CircleShape
                                )
                        )
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = option.label,
                                fontSize = 13.5.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                color = titleColor
                            )
                            if (!option.description.isNullOrBlank()) {
                                Text(
                                    text = option.description,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = ZhixuColors.InkMuted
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
fun RenderTextInputNode(
    spec: A2uiFormFieldSpec.TextInput,
    value: String,
    errorText: String?,
    enabled: Boolean,
    isSubmittedReplay: Boolean,
    onValueChange: (String) -> Unit
) {
    val cpLen = unicodeCodePointLength(value.trim())
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (spec.required && enabled) "${spec.label} *" else spec.label,
                fontSize = 13.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = ZhixuColors.InkPrimary
            )
            if (enabled) {
                Text(
                    text = "$cpLen / ${spec.maxLength}",
                    fontSize = 11.5.sp,
                    color = if (errorText != null || cpLen > spec.maxLength) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                )
            }
        }

        if (enabled) {
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                isError = errorText != null,
                placeholder = spec.placeholder?.let { ph ->
                    { Text(ph, fontSize = 13.sp, color = ZhixuColors.InkSubtle) }
                },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                shape = RoundedCornerShape(12.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = ZhixuColors.SheetWhite,
                    unfocusedContainerColor = ZhixuColors.PaperBg,
                    focusedBorderColor = ZhixuColors.CinnabarRed,
                    unfocusedBorderColor = ZhixuColors.ButtonBorder,
                    errorBorderColor = ZhixuColors.CinnabarRed
                ),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.5.sp),
                modifier = Modifier.fillMaxWidth()
            )
            if (!errorText.isNullOrBlank()) {
                Text(
                    text = errorText,
                    fontSize = 11.5.sp,
                    color = ZhixuColors.CinnabarRed
                )
            }
        } else {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ZhixuColors.PanelBg.copy(alpha = 0.5f),
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                val display = when {
                    value.isNotBlank() -> value
                    isSubmittedReplay -> "未填写"
                    else -> spec.placeholder ?: "未填写"
                }
                Text(
                    text = display,
                    fontSize = 13.sp,
                    color = if (value.isNotBlank()) ZhixuColors.InkPrimary else ZhixuColors.InkMuted,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                )
            }
        }
    }
}

enum class ChartBarTone {
    STONE,
    ACCENT,
    GREEN
}

fun chartBarToneColor(
    tone: ChartBarTone,
    palette: ZhixuPalette = LightZhixuPalette
): Color = when (tone) {
    ChartBarTone.STONE -> palette.chartStone
    ChartBarTone.ACCENT -> palette.cinnabarRed
    ChartBarTone.GREEN -> palette.liveGreen
}

fun chartBarToneLabelColor(
    tone: ChartBarTone,
    palette: ZhixuPalette = LightZhixuPalette
): Color = when (tone) {
    ChartBarTone.STONE -> palette.inkMuted
    ChartBarTone.ACCENT -> palette.cinnabarRed
    ChartBarTone.GREEN -> palette.liveGreen
}

fun chartBarToneLabelArgb(
    tone: ChartBarTone,
    palette: ZhixuPalette = LightZhixuPalette
): Int = chartBarToneLabelColor(tone, palette).toArgb()

private fun parseToneString(tone: String): ChartBarTone = when (tone) {
    "green" -> ChartBarTone.GREEN
    "neutral" -> ChartBarTone.STONE
    else -> ChartBarTone.ACCENT
}

fun resolveSeriesBaseTone(
    spec: A2uiChartSpec,
    seriesIndex: Int,
    chartIndex: Int = 0
): ChartBarTone {
    val s = spec.series.getOrNull(seriesIndex) ?: return ChartBarTone.ACCENT
    if (spec.series.size == 1) {
        return when {
            s.tone == "green" -> ChartBarTone.GREEN
            s.tone == "neutral" -> ChartBarTone.STONE
            chartIndex % 2 == 1 -> ChartBarTone.GREEN
            else -> ChartBarTone.ACCENT
        }
    }
    val hasDistinctTones = spec.series.map { it.tone }.distinct().size == spec.series.size
    if (hasDistinctTones) return parseToneString(s.tone)
    return if (spec.chartType == "line") {
        when (seriesIndex % 3) {
            0 -> ChartBarTone.ACCENT
            1 -> ChartBarTone.GREEN
            else -> ChartBarTone.STONE
        }
    } else {
        when (seriesIndex % 3) {
            0 -> ChartBarTone.STONE
            1 -> ChartBarTone.ACCENT
            else -> ChartBarTone.GREEN
        }
    }
}

fun resolveBarTone(
    spec: A2uiChartSpec,
    seriesIndex: Int,
    categoryIndex: Int,
    chartIndex: Int = 0
): ChartBarTone {
    val catCount = spec.xLabels.size
    if (spec.series.size == 1) {
        val emphasis = resolveSeriesBaseTone(spec, 0, chartIndex)
        return when {
            catCount <= 1 -> emphasis
            catCount == 2 -> if (categoryIndex == 0) ChartBarTone.STONE else emphasis
            else -> when (categoryIndex) {
                0 -> ChartBarTone.STONE
                catCount - 1 -> ChartBarTone.GREEN
                else -> ChartBarTone.ACCENT
            }
        }
    }
    val base = resolveSeriesBaseTone(spec, seriesIndex, chartIndex)
    if (
        spec.series.size == 2 &&
        catCount >= 3 &&
        seriesIndex == 1 &&
        categoryIndex == catCount - 1 &&
        resolveSeriesBaseTone(spec, 0, chartIndex) != ChartBarTone.GREEN
    ) {
        return ChartBarTone.GREEN
    }
    return base
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RenderNativeChartCard(spec: A2uiChartSpec, chartIndex: Int = 0) {
    val scale = remember(spec) { computeChartScale(spec.chartType, spec.series) }
    var selectedCategory by remember(spec) {
        mutableStateOf<Int?>(if (spec.xLabels.isNotEmpty()) spec.xLabels.lastIndex else null)
    }
    var showFullscreen by remember(spec) { mutableStateOf(false) }
    var isExporting by remember(spec) { mutableStateOf(false) }
    val summary = remember(spec) { buildChartAccessibilitySummary(spec) }
    val density = LocalDensity.current
    val shareVisualPng = rememberVisualPngSharer()
    val palette = LocalZhixuColors.current
    val scope = rememberCoroutineScope()
    val captureLayer = rememberGraphicsLayer()
    val textMeasurer = rememberTextMeasurer()

    val exportSubtitle = remember(spec) {
        spec.series.joinToString(" · ") { s ->
            if (spec.unit.isNotBlank()) "${s.name}（${spec.unit}）" else s.name
        }
    }

    fun triggerSharePng() {
        if (isExporting) return
        isExporting = true
        scope.launch {
            runCatching {
                val img = captureLayer.toImageBitmap()
                shareVisualPng(
                    spec.title,
                    exportSubtitle,
                    img,
                    density.density,
                    palette.isDark
                )
            }
            isExporting = false
        }
    }

    @Composable
    fun ChartBodyContent(isFullscreen: Boolean) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            spec.series.forEachIndexed { sIdx, s ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(chartBarToneColor(resolveSeriesBaseTone(spec, sIdx, chartIndex), palette))
                    )
                    Text(
                        text = if (spec.unit.isNotBlank()) "${s.name}（${spec.unit}）" else s.name,
                        fontSize = 11.5.sp,
                        color = ZhixuColors.InkMuted
                    )
                }
            }
        }

        val activeIdx = selectedCategory?.takeIf { it in spec.xLabels.indices }
        if (activeIdx != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = ZhixuColors.PaperBg,
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                val readout = spec.series.joinToString(" · ") { s ->
                    "${s.name} ${formatChartValue(s.values[activeIdx], spec.unit)}"
                }
                Text(
                    text = "${spec.xLabels[activeIdx]}：$readout",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = ZhixuColors.InkPrimary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                )
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val containerWidthDp = maxWidth
            val minSlotDp = if (spec.xLabels.size > 5) 66.dp else 56.dp
            val leftGutterDp = 44.dp
            val rightGutterDp = 8.dp
            val minPlotWidthDp = minSlotDp * spec.xLabels.size + leftGutterDp + rightGutterDp
            val chartWidthDp = maxOf(containerWidthDp, minPlotWidthDp)
            val needsScroll = chartWidthDp > containerWidthDp
            val yAxisStyle = remember(palette) {
                TextStyle(
                    fontSize = 10.5.sp,
                    color = palette.inkSubtle
                )
            }
            val labelStyle = remember(palette) {
                TextStyle(
                    fontSize = 11.5.sp,
                    color = palette.inkMuted,
                    fontWeight = FontWeight.Normal
                )
            }
            val activeLabelStyle = remember(palette) {
                TextStyle(
                    fontSize = 11.5.sp,
                    color = palette.inkPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
            val baseValueStyle = remember(palette) {
                TextStyle(
                    fontSize = 11.sp,
                    color = palette.inkPrimary,
                    fontWeight = FontWeight.Bold
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (needsScroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            ) {
                val plotModifier = if (!isFullscreen) {
                    Modifier.drawWithContent {
                        captureLayer.record {
                            this@drawWithContent.drawContent()
                        }
                        drawLayer(captureLayer)
                    }
                } else {
                    Modifier
                }
                Box(modifier = plotModifier.background(ZhixuColors.SheetWhite)) {
                    Canvas(
                        modifier = Modifier
                            .width(chartWidthDp)
                            .height(if (isFullscreen) 240.dp else 188.dp)
                            .pointerInput(spec) {
                                detectTapGestures { offset ->
                                    val count = spec.xLabels.size.coerceAtLeast(1)
                                    val leftPadPx = leftGutterDp.toPx()
                                    val rightPadPx = rightGutterDp.toPx()
                                    val plotW = (size.width - leftPadPx - rightPadPx).coerceAtLeast(1f)
                                    val relX = (offset.x - leftPadPx).coerceIn(0f, plotW)
                                    val slotW = plotW / count.toFloat()
                                    val tapped = floor(relX / slotW).toInt().coerceIn(0, count - 1)
                                    selectedCategory = tapped
                                }
                            }
                    ) {
                        val topPad = 24.dp.toPx()
                        val bottomPad = 28.dp.toPx()
                        val leftPad = leftGutterDp.toPx()
                        val rightPad = rightGutterDp.toPx()
                        val plotLeft = leftPad
                        val plotRight = (size.width - rightPad).coerceAtLeast(plotLeft + 24f)
                        val plotWidth = plotRight - plotLeft
                        val plotHeight = (size.height - topPad - bottomPad).coerceAtLeast(24f)
                        val plotBottom = topPad + plotHeight
                        val span = (scale.maxVal - scale.minVal).coerceAtLeast(1e-9)
                        fun yFor(v: Double): Float {
                            val ratio = ((scale.maxVal - v) / span).toFloat().coerceIn(0f, 1f)
                            return topPad + ratio * plotHeight
                        }

                        val zeroY = topPad + scale.zeroRatioFromTop * plotHeight
                        val tickUnit = if (spec.unit.length <= 2) spec.unit else ""

                        // Subtle horizontal guides & right-aligned left Y-axis tick labels
                        listOf(
                            0f to scale.maxVal,
                            0.5f to (scale.maxVal + scale.minVal) / 2.0,
                            1f to scale.minVal
                        ).forEach { (frac, tickVal) ->
                            val gy = topPad + frac * plotHeight
                            drawLine(
                                color = palette.chartGridLine,
                                start = Offset(plotLeft, gy),
                                end = Offset(plotRight, gy),
                                strokeWidth = 0.8.dp.toPx()
                            )
                            val tickLayout = textMeasurer.measure(
                                text = formatChartValue(tickVal, tickUnit),
                                style = yAxisStyle,
                                maxLines = 1
                            )
                            drawText(
                                textLayoutResult = tickLayout,
                                topLeft = Offset(
                                    x = (plotLeft - 8.dp.toPx() - tickLayout.size.width).coerceAtLeast(0f),
                                    y = (gy - tickLayout.size.height / 2f).coerceIn(0f, (size.height - tickLayout.size.height).coerceAtLeast(0f))
                                )
                            )
                        }

                        val catCount = spec.xLabels.size
                        val slotW = plotWidth / catCount.toFloat()

                        if (spec.chartType == "bar") {
                            val sCount = spec.series.size
                            val gap = if (sCount > 1) 6.dp.toPx() else 0f
                            val maxBarW = when (sCount) {
                                1 -> 38.dp.toPx()
                                2 -> 28.dp.toPx()
                                else -> 22.dp.toPx()
                            }
                            val maxGroupW = maxBarW * sCount + gap * (sCount - 1)
                            val groupW = (slotW * 0.68f).coerceAtMost(maxGroupW)
                            val barW = ((groupW - gap * (sCount - 1)) / sCount).coerceIn(6.dp.toPx(), maxBarW)
                            val totalGroupW = barW * sCount + gap * (sCount - 1)
                            val topCorner = CornerRadius(6.dp.toPx(), 6.dp.toPx())

                            for (c in 0 until catCount) {
                                val groupStart = plotLeft + c * slotW + (slotW - totalGroupW) / 2f
                                spec.series.forEachIndexed { sIdx, s ->
                                    val valD = s.values[c]
                                    val yVal = yFor(valD)
                                    val topY = minOf(yVal, zeroY)
                                    val barH = abs(zeroY - yVal).coerceAtLeast(2.dp.toPx())
                                    val bx = groupStart + sIdx * (barW + gap)
                                    val barTone = resolveBarTone(spec, sIdx, c, chartIndex)
                                    val barColor = chartBarToneColor(barTone, palette)
                                    val rect = Rect(bx, topY, bx + barW, topY + barH)
                                    val barPath = Path().apply {
                                        if (valD >= 0.0) {
                                            addRoundRect(
                                                RoundRect(
                                                    rect = rect,
                                                    topLeft = topCorner,
                                                    topRight = topCorner,
                                                    bottomRight = CornerRadius.Zero,
                                                    bottomLeft = CornerRadius.Zero
                                                )
                                            )
                                        } else {
                                            addRoundRect(
                                                RoundRect(
                                                    rect = rect,
                                                    topLeft = CornerRadius.Zero,
                                                    topRight = CornerRadius.Zero,
                                                    bottomRight = topCorner,
                                                    bottomLeft = topCorner
                                                )
                                            )
                                        }
                                    }
                                    drawPath(path = barPath, color = barColor)
                                    if (spec.showValues && catCount <= 8) {
                                        val txt = formatChartValue(valD, "")
                                        val valLayout = textMeasurer.measure(
                                            text = txt,
                                            style = baseValueStyle.copy(color = chartBarToneLabelColor(barTone, palette)),
                                            maxLines = 1
                                        )
                                        val ty = if (valD >= 0.0) {
                                            (topY - valLayout.size.height - 4.dp.toPx()).coerceAtLeast(2.dp.toPx())
                                        } else {
                                            (topY + barH + 3.dp.toPx()).coerceAtMost((plotBottom + 14.dp.toPx() - valLayout.size.height).coerceAtLeast(0f))
                                        }
                                        drawText(
                                            textLayoutResult = valLayout,
                                            topLeft = Offset(
                                                x = (bx + barW / 2f - valLayout.size.width / 2f).coerceIn(0f, (size.width - valLayout.size.width).coerceAtLeast(0f)),
                                                y = ty
                                            )
                                        )
                                    }
                                }
                            }
                        } else {
                            // Line chart
                            spec.series.forEachIndexed { sIdx, s ->
                                val tone = resolveSeriesBaseTone(spec, sIdx, chartIndex)
                                val color = chartBarToneColor(tone, palette)
                                val points = (0 until catCount).map { c ->
                                    Offset(plotLeft + c * slotW + slotW / 2f, yFor(s.values[c]))
                                }
                                if (points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(points[0].x, points[0].y)
                                        for (idx in 1 until points.size) {
                                            lineTo(points[idx].x, points[idx].y)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = color,
                                        style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                                val toneColor = chartBarToneLabelColor(tone, palette)
                                points.forEachIndexed { c, pt ->
                                    val radius = if (c == activeIdx) 5.dp.toPx() else 3.8.dp.toPx()
                                    drawCircle(color = palette.sheetWhite, radius = radius + 1.5.dp.toPx(), center = pt)
                                    drawCircle(color = color, radius = radius, center = pt)
                                    if (spec.showValues && catCount <= 8) {
                                        val valLayout = textMeasurer.measure(
                                            text = formatChartValue(s.values[c], ""),
                                            style = baseValueStyle.copy(color = toneColor),
                                            maxLines = 1
                                        )
                                        drawText(
                                            textLayoutResult = valLayout,
                                            topLeft = Offset(
                                                x = (pt.x - valLayout.size.width / 2f).coerceIn(0f, (size.width - valLayout.size.width).coerceAtLeast(0f)),
                                                y = (pt.y - valLayout.size.height - 6.dp.toPx()).coerceAtLeast(2.dp.toPx())
                                            )
                                        )
                                    }
                                }
                            }
                        }

                        // Crisp horizontal baseline drawn on top of bar bottom edges for flush finish
                        drawLine(
                            color = palette.chartBaseline,
                            start = Offset(plotLeft, zeroY),
                            end = Offset(plotRight, zeroY),
                            strokeWidth = 1.2.dp.toPx()
                        )

                        // X-axis labels (bold ink for active category)
                        val maxChars = if (catCount <= 4) 10 else 6
                        for (c in 0 until catCount) {
                            val raw = spec.xLabels[c]
                            val display = if (raw.length > maxChars) "${raw.take(maxChars - 1)}…" else raw
                            val cx = plotLeft + c * slotW + slotW / 2f
                            val lblLayout = textMeasurer.measure(
                                text = display,
                                style = if (c == activeIdx) activeLabelStyle else labelStyle,
                                maxLines = 1
                            )
                            drawText(
                                textLayoutResult = lblLayout,
                                topLeft = Offset(
                                    x = (cx - lblLayout.size.width / 2f).coerceIn(0f, (size.width - lblLayout.size.width).coerceAtLeast(0f)),
                                    y = (size.height - lblLayout.size.height - 4.dp.toPx()).coerceAtLeast(0f)
                                )
                            )
                        }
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
                .padding(12.dp)
                .semantics { contentDescription = summary },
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

            ChartBodyContent(isFullscreen = false)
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
                    ChartBodyContent(isFullscreen = true)
                }
            }
        }
    }
}
