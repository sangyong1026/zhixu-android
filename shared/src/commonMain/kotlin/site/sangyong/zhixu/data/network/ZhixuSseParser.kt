package site.sangyong.zhixu.data.network

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import site.sangyong.zhixu.data.model.AgentContextWindowDto
import site.sangyong.zhixu.data.model.AgentSseEvent

/**
 * Shared cross-platform SSE event parser for `/api/agent/tasks/{tid}/stream`.
 */
object ZhixuSseParser {
    val defaultJson: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    fun parsePayload(
        type: String?,
        data: String,
        sseId: String? = null,
        json: Json = defaultJson
    ): AgentSseEvent? = runCatching {
        val obj = json.parseToJsonElement(data).jsonObject
        val fallbackEid = sseId?.toIntOrNull() ?: 0
        when (type) {
            "context" -> {
                val primary = obj["context_window"]?.let { el ->
                    if (el is JsonObject) json.decodeFromJsonElement(AgentContextWindowDto.serializer(), el) else null
                }
                val aux = obj["auxiliary_context_window"]?.let { el ->
                    if (el is JsonObject) json.decodeFromJsonElement(AgentContextWindowDto.serializer(), el) else null
                }
                AgentSseEvent.Context(primary, aux)
            }
            "complete" -> AgentSseEvent.Complete(obj["state"]?.jsonPrimitive?.contentOrNull ?: "answered")
            "a2ui" -> parseA2uiSurfaceEvent(obj, fallbackId = fallbackEid)
            "surface_status" -> parseSurfaceStatusEvent(obj, fallbackId = fallbackEid)
            else -> {
                val eid = obj["id"]?.jsonPrimitive?.intOrNull ?: fallbackEid
                when (obj["type"]?.jsonPrimitive?.contentOrNull) {
                    "delta" -> AgentSseEvent.Delta(eid, obj["text"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    "reset" -> AgentSseEvent.Reset(eid)
                    "status" -> AgentSseEvent.Status(
                        id = eid,
                        action = obj["action"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        state = obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        label = obj["label"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    )
                    "tool_result" -> AgentSseEvent.ToolResult(
                        id = eid,
                        tool = obj["tool"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                        failed = obj["failed"]?.jsonPrimitive?.booleanOrNull == true
                    )
                    "done" -> AgentSseEvent.Done(eid, obj["state"]?.jsonPrimitive?.contentOrNull.orEmpty())
                    "surfaceStatus" -> parseSurfaceStatusEvent(obj, fallbackId = eid)
                    "createSurface", "updateComponents", "updateDataModel", "surface_update" ->
                        parseA2uiSurfaceEvent(obj, fallbackId = eid)
                    else -> null
                }
            }
        }
    }.getOrNull()

    private fun parseSurfaceStatusEvent(obj: JsonObject, fallbackId: Int = 0): AgentSseEvent.SurfaceStatus? {
        val surfaceId = (obj["surfaceId"]?.jsonPrimitive?.contentOrNull
            ?: obj["surface_id"]?.jsonPrimitive?.contentOrNull)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val state = obj["state"]?.jsonPrimitive?.contentOrNull
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val componentType = (obj["componentType"]?.jsonPrimitive?.contentOrNull
            ?: obj["component_type"]?.jsonPrimitive?.contentOrNull)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: "Card"
        val label = obj["label"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
        val eid = obj["id"]?.jsonPrimitive?.intOrNull ?: fallbackId
        return AgentSseEvent.SurfaceStatus(
            id = eid,
            surfaceId = surfaceId,
            componentType = componentType,
            state = state,
            label = label
        )
    }

    private fun parseA2uiSurfaceEvent(obj: JsonObject, fallbackId: Int = 0): AgentSseEvent.SurfaceUpdate? {
        val surfaceId = obj["surfaceId"]?.jsonPrimitive?.contentOrNull
            ?: obj["surface_id"]?.jsonPrimitive?.contentOrNull
            ?: return null
        val op = obj["type"]?.jsonPrimitive?.contentOrNull
            ?: obj["op"]?.jsonPrimitive?.contentOrNull
            ?: "surface_update"
        val eid = obj["id"]?.jsonPrimitive?.intOrNull ?: fallbackId
        return AgentSseEvent.SurfaceUpdate(
            id = eid,
            surfaceId = surfaceId,
            op = op,
            payload = obj
        )
    }
}
