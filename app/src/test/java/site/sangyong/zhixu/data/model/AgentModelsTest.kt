package site.sangyong.zhixu.data.model

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import site.sangyong.zhixu.data.network.InMemoryAuthStateStore
import site.sangyong.zhixu.data.network.ZhixuNetworkClient

class AgentModelsTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    @Test
    fun `decodes conversation detail with SQLite integer booleans and nullable counts`() {
        val raw = """
        {
          "conversation_id": "conv_1",
          "title": "实验分析对话",
          "turns": [
            {
              "id": "t1",
              "kind": "chat",
              "state": "answered",
              "stage": "done",
              "created": 1700000000.0,
              "updated": 1700000010.0,
              "instruction": "统计均值",
              "summary": "已完成统计。",
              "has_csv_result": 1,
              "artifact_count": null,
              "web_source_count": 2
            },
            {
              "id": "t2",
              "kind": "modify",
              "state": "applied",
              "effective_state": "undone",
              "stage": "done",
              "created": 1700000020.0,
              "updated": 1700000030.0,
              "has_csv_result": 0
            }
          ],
          "latest_task": {
            "id": "t1",
            "conversation_id": "conv_1",
            "kind": "chat",
            "state": "answered",
            "stage": "done",
            "instruction": "统计均值",
            "message_entry": true,
            "context_window": {
              "unit": "tokens",
              "scope": "conversation",
              "context_window_tokens": 128000,
              "actual_input_tokens": 2560,
              "model": "gpt-test"
            },
            "output": {
              "reply": "均值结果如下。",
              "route": {"action": "general"},
              "csv_result": {"name": "table.csv", "total": 10},
              "artifacts": [
                {"id": "f1", "name": "plot.png", "size": 2048, "url": "/api/agent/files/f1"}
              ],
              "web_sources": [
                {"id": "w1", "url": "https://example.com/a", "title": "Paper A", "read_characters": 1200, "total_characters": 2400, "partial": true, "excerpt": "hello"}
              ],
              "general_steps": [
                {"id": "s1", "tool": "python", "label": "绘制分布图", "state": "done", "duration": 2.4, "output_names": ["plot.png"]}
              ]
            },
            "usage": {"total_tokens": 4200}
          },
          "history": {"can_undo": true, "can_redo": false},
          "material_selection": {
            "papers": [{"id": "${"a".repeat(64)}", "pages": [1, 3]}],
            "annotations": [{"id": "ann_1", "include_understanding": false}]
          }
        }
        """.trimIndent()

        val decoded = json.decodeFromString(AgentConversationDetailResponse.serializer(), raw)
        assertEquals("conv_1", decoded.conversationId)
        assertEquals(2, decoded.turns.size)
        assertTrue(decoded.turns[0].hasCsvResultBool)
        assertFalse(decoded.turns[1].hasCsvResultBool)
        assertEquals("undone", decoded.turns[1].resolvedState)
        assertTrue(decoded.history.canUndo)
        assertFalse(decoded.history.canRedo)

        val ctx = decoded.latestTask.contextWindow
        assertNotNull(ctx)
        assertEquals("2.0%", ctx!!.formattedPercent)

        val artifacts = AgentOutputParser.artifacts(decoded.latestTask.output)
        assertEquals(1, artifacts.size)
        assertTrue(artifacts[0].isImage)
        assertEquals("/api/agent/files/f1?preview=true", artifacts[0].previewUrl)

        val steps = AgentOutputParser.generalSteps(decoded.latestTask.output, decoded.latestTask.state, emptyList())
        assertEquals(1, steps.size)
        assertEquals("生成：plot.png", steps[0].detail)

        val sources = AgentOutputParser.webSources(decoded.latestTask.output)
        assertEquals(1, sources.size)
        assertEquals("example.com", sources[0].host)
        assertEquals(4200, AgentOutputParser.totalTokens(decoded.latestTask.usage))
    }

    @Test
    fun `payload builder omits null conversation and revision keys`() {
        val payload = AgentMessagePayloadBuilder.build(
            instruction = "总结论文",
            operationId = "op-1",
            conversationId = null,
            papers = listOf(AgentPaperSelection("pid1", listOf(2))),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null
        )
        assertFalse(payload.containsKey("conversation_id"))
        assertFalse(payload.containsKey("revision"))
        assertFalse(payload.containsKey("slide_id"))
        assertTrue(payload.containsKey("papers"))
        assertTrue(payload.containsKey("annotations"))
        assertTrue(payload.containsKey("file_ids"))
        val catalogs = payload["client_capabilities"]?.jsonObject?.get("catalogs")?.jsonArray
            ?.map { it.jsonPrimitive.content }
        assertEquals(AGENT_A2UI_CATALOGS, catalogs)
        val features = payload["client_capabilities"]?.jsonObject?.get("features")?.jsonArray
            ?.map { it.jsonPrimitive.content }
        assertEquals(AGENT_A2UI_FEATURES, features)
    }

    @Test
    fun `user_action payload matches fixture contract and omits material arrays`() {
        val fixture = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-user-action.json")).readText()
        ).jsonObject
        val ua = fixture["user_action"]!!.jsonObject
        val built = AgentMessagePayloadBuilder.build(
            instruction = fixture["instruction"]!!.jsonPrimitive.content,
            operationId = fixture["operation_id"]!!.jsonPrimitive.content,
            conversationId = fixture["conversation_id"]!!.jsonPrimitive.content,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = "rev_2",
            slideId = "s_1",
            userAction = AgentUserActionPayload(
                surfaceId = ua["surface_id"]!!.jsonPrimitive.content,
                sourceTaskId = ua["source_task_id"]!!.jsonPrimitive.content,
                componentId = ua["component_id"]!!.jsonPrimitive.content,
                action = ua["action"]!!.jsonPrimitive.content,
                values = ua["values"]!!.jsonObject
            )
        )

        assertFalse(built.containsKey("papers"))
        assertFalse(built.containsKey("annotations"))
        assertFalse(built.containsKey("file_ids"))
        assertFalse(built.containsKey("visual_intent"))
        assertEquals(fixture["operation_id"], built["operation_id"])
        assertEquals(fixture["conversation_id"], built["conversation_id"])
        assertEquals(fixture["instruction"], built["instruction"])
        val fixtureCatalogs = fixture["client_capabilities"]!!.jsonObject["catalogs"]!!.jsonArray
            .map { it.jsonPrimitive.content }
        val builtCatalogs = built["client_capabilities"]!!.jsonObject["catalogs"]!!.jsonArray
            .map { it.jsonPrimitive.content }
        val fixtureFeatures = fixture["client_capabilities"]!!.jsonObject["features"]!!.jsonArray
            .map { it.jsonPrimitive.content }
        val builtFeatures = built["client_capabilities"]!!.jsonObject["features"]!!.jsonArray
            .map { it.jsonPrimitive.content }
        assertTrue(builtCatalogs.containsAll(fixtureCatalogs))
        assertTrue(builtFeatures.containsAll(fixtureFeatures))
        assertEquals(AGENT_A2UI_CATALOGS, builtCatalogs)
        assertEquals(AGENT_A2UI_FEATURES, builtFeatures)
        assertEquals(ua, built["user_action"])
        assertEquals("rev_2", built["revision"]?.jsonPrimitive?.content)
        assertEquals("s_1", built["slide_id"]?.jsonPrimitive?.content)
    }

    @Test
    fun `includes v3 flowchart capabilities and visual_intent only on normal messages`() {
        assertTrue(AGENT_A2UI_CATALOGS.contains(AGENT_A2UI_CATALOG_V3))
        assertTrue(AGENT_A2UI_FEATURES.contains(AGENT_VISUAL_INTENT_FLOWCHART))

        val normalDefault = AgentMessagePayloadBuilder.build(
            instruction = "解释算法流程",
            operationId = "op-norm-1",
            conversationId = null,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            visualIntent = null
        )
        assertFalse(normalDefault.containsKey("visual_intent"))

        val normalFlow = AgentMessagePayloadBuilder.build(
            instruction = "解释算法流程",
            operationId = "op-flow-1",
            conversationId = null,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            visualIntent = AGENT_VISUAL_INTENT_FLOWCHART
        )
        assertEquals("flowchart", normalFlow["visual_intent"]?.jsonPrimitive?.content)

        val actionFlow = AgentMessagePayloadBuilder.build(
            instruction = "",
            operationId = "op-act-1",
            conversationId = "conv_1",
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            userAction = AgentUserActionPayload(
                surfaceId = "s_1",
                sourceTaskId = "t_1",
                componentId = "btn_1",
                action = "clarify.submit",
                values = json.parseToJsonElement("""{"structure":"by_method"}""").jsonObject
            ),
            visualIntent = AGENT_VISUAL_INTENT_FLOWCHART
        )
        assertFalse(actionFlow.containsKey("visual_intent"))
    }

    @Test
    fun `parseApiError extracts v2 error code and fallback message`() {
        val client = ZhixuNetworkClient(InMemoryAuthStateStore("https://zhixu.sangyong.site"))
        val ex409 = HttpException(
            Response.error<String>(
                409,
                """{"detail":"表单已提交，请看后续回复。","code":"action_already_submitted"}"""
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val parsed409 = client.parseApiError(ex409)
        assertEquals(409, parsed409.httpStatus)
        assertEquals("action_already_submitted", parsed409.code)
        assertEquals("表单已提交，请看后续回复。", parsed409.message)

        val ex422NoDetail = HttpException(
            Response.error<String>(
                422,
                """{"code":"invalid_user_action"}"""
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val parsed422 = client.parseApiError(ex422NoDetail)
        assertEquals(422, parsed422.httpStatus)
        assertEquals("invalid_user_action", parsed422.code)
        assertEquals("选项填写有误，请核对后再提交。", parsed422.message)
    }

    @Test
    fun `parses SSE events for delta, context, status, and complete`() {
        val client = ZhixuNetworkClient(InMemoryAuthStateStore("https://zhixu.sangyong.site"))

        val delta = client.parseSsePayload(null, """{"id":1,"type":"delta","text":"你好"}""")
        assertEquals(AgentSseEvent.Delta(1, "你好"), delta)

        val status = client.parseSsePayload(null, """{"id":2,"type":"status","action":"generate","label":"设计页面"}""")
        assertEquals(AgentSseEvent.Status(2, "generate", "", "设计页面"), status)

        val ctx = client.parseSsePayload("context", """{"context_window":{"unit":"tokens","scope":"conversation","context_window_tokens":1000,"actual_input_tokens":250},"auxiliary_context_window":null}""") as? AgentSseEvent.Context
        assertNotNull(ctx)
        assertEquals("25%", ctx!!.contextWindow!!.formattedPercent)
        assertNull(ctx.auxiliaryContextWindow)

        val complete = client.parseSsePayload("complete", """{"state":"answered"}""")
        assertEquals(AgentSseEvent.Complete("answered"), complete)

        val a2uiEvent = client.parseSsePayload(
            "a2ui",
            """{"id":3,"surfaceId":"summary_1","type":"createSurface","catalogId":"zhixu.paper.v1","components":[{"id":"t1","type":"Text","text":"核心发现"}]}"""
        ) as? AgentSseEvent.SurfaceUpdate
        assertNotNull(a2uiEvent)
        assertEquals("summary_1", a2uiEvent!!.surfaceId)
        assertEquals("createSurface", a2uiEvent.op)

        val inlineCreateSurface = client.parseSsePayload(
            null,
            """{"id":4,"type":"updateComponents","surface_id":"metrics_2","components":[]}"""
        ) as? AgentSseEvent.SurfaceUpdate
        assertNotNull(inlineCreateSurface)
        assertEquals("metrics_2", inlineCreateSurface!!.surfaceId)
        assertEquals("updateComponents", inlineCreateSurface.op)

        val surfaceStatus = client.parseSsePayload(
            "surface_status",
            """{"id":12,"type":"surfaceStatus","surfaceId":"t1_research","componentType":"Timeline","state":"building","label":"正在整理时间轴…"}"""
        ) as? AgentSseEvent.SurfaceStatus
        assertEquals(
            AgentSseEvent.SurfaceStatus(
                id = 12,
                surfaceId = "t1_research",
                componentType = "Timeline",
                state = "building",
                label = "正在整理时间轴…"
            ),
            surfaceStatus
        )
        assertEquals(12, surfaceStatus?.numericEventId)

        val fallbackStatus = client.parseSsePayload(
            null,
            """{"type":"surfaceStatus","surface_id":"t1_summary","state":"validating"}""",
            sseId = "15"
        ) as? AgentSseEvent.SurfaceStatus
        assertEquals(
            AgentSseEvent.SurfaceStatus(
                id = 15,
                surfaceId = "t1_summary",
                componentType = "Card",
                state = "validating",
                label = ""
            ),
            fallbackStatus
        )
    }

    @Test
    fun `v2ToolCalls folds start and completion into one step`() {
        val out = json.parseToJsonElement("""
            {
              "events": [
                {"tool": "read_source", "state": "running", "time": 10.0, "label": "阅读原文"},
                {"tool": "read_source", "state": "done", "time": 12.5, "label": "阅读原文"}
              ]
            }
        """.trimIndent()) as kotlinx.serialization.json.JsonObject

        val folded = AgentOutputParser.v2ToolCalls(out)
        assertEquals(1, folded.size)
        assertEquals("done", folded[0].state)
        assertEquals(2.5, folded[0].durationSec ?: 0.0, 0.001)
    }

    @Test
    fun `capabilities decoding and web_search payload contract`() {
        val capEnabled = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{"web_search":{"available":true}}"""
        )
        assertTrue(capEnabled.webSearchAvailable)

        val capDisabled = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{"web_search":{"available":false}}"""
        )
        assertFalse(capDisabled.webSearchAvailable)

        val capMissing = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{}"""
        )
        assertFalse(capMissing.webSearchAvailable)

        val msgWithoutSearch = AgentMessagePayloadBuilder.build(
            instruction = "普通问题",
            operationId = "op-ws-off",
            conversationId = null,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            webSearch = false
        )
        assertFalse(msgWithoutSearch.containsKey("web_search"))

        val msgWithSearch = AgentMessagePayloadBuilder.build(
            instruction = "查最新进展",
            operationId = "op-ws-on",
            conversationId = "conv_1",
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            webSearch = true
        )
        assertEquals(true, msgWithSearch["web_search"]?.jsonPrimitive?.content?.toBoolean())

        val actionEvenIfFlagged = AgentMessagePayloadBuilder.build(
            instruction = "",
            operationId = "op-ws-ua",
            conversationId = "conv_1",
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            userAction = AgentUserActionPayload(
                surfaceId = "s1",
                sourceTaskId = "t1",
                componentId = "btn1",
                action = "submit",
                values = json.parseToJsonElement("""{"ok":true}""").jsonObject
            ),
            webSearch = true
        )
        assertFalse(actionEvenIfFlagged.containsKey("web_search"))
    }

    @Test
    fun `parseApiError extracts web_search_unavailable on HTTP 503`() {
        val client = ZhixuNetworkClient(InMemoryAuthStateStore("https://zhixu.sangyong.site"))
        val ex503Top = HttpException(
            Response.error<String>(
                503,
                """{"detail":"联网搜索服务不可用。","code":"web_search_unavailable"}"""
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val parsedTop = client.parseApiError(ex503Top)
        assertEquals(503, parsedTop.httpStatus)
        assertEquals("web_search_unavailable", parsedTop.code)
        assertEquals("联网搜索服务不可用。", parsedTop.message)

        val ex503Nested = HttpException(
            Response.error<String>(
                503,
                """{"detail":{"code":"web_search_unavailable"}}"""
                    .toResponseBody("application/json".toMediaType())
            )
        )
        val parsedNested = client.parseApiError(ex503Nested)
        assertEquals(503, parsedNested.httpStatus)
        assertEquals("web_search_unavailable", parsedNested.code)
        assertEquals("当前联网搜索服务暂不可用，可关闭联网搜索后重新发送。", parsedNested.message)
    }

    @Test
    fun `capabilities availableResearchLayouts and research_layout payload builder contract`() {
        val caps = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{"a2ui":{"catalogs":["zhixu.paper.v4"],"features":["data_table","tabs","timeline","ui_context"]}}"""
        )
        assertEquals(
            listOf(
                AGENT_RESEARCH_LAYOUT_DATA_TABLE,
                AGENT_RESEARCH_LAYOUT_TABS,
                AGENT_RESEARCH_LAYOUT_ACCORDION,
                AGENT_RESEARCH_LAYOUT_TIMELINE
            ),
            caps.availableResearchLayouts
        )

        val msgWithLayout = AgentMessagePayloadBuilder.build(
            instruction = "对比各模型均值",
            operationId = "op-rl-1",
            conversationId = null,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            researchLayout = AGENT_RESEARCH_LAYOUT_DATA_TABLE
        )
        assertEquals("data_table", msgWithLayout["research_layout"]?.jsonPrimitive?.content)

        // Mutually exclusive with visual_intent and omitted on user_action
        val msgFlowOverrides = AgentMessagePayloadBuilder.build(
            instruction = "画流程图",
            operationId = "op-rl-2",
            conversationId = null,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            visualIntent = AGENT_VISUAL_INTENT_FLOWCHART,
            researchLayout = AGENT_RESEARCH_LAYOUT_DATA_TABLE
        )
        assertEquals("flowchart", msgFlowOverrides["visual_intent"]?.jsonPrimitive?.content)
        assertFalse(msgFlowOverrides.containsKey("research_layout"))

        val actionMsg = AgentMessagePayloadBuilder.build(
            instruction = "",
            operationId = "op-rl-3",
            conversationId = "conv_1",
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            userAction = AgentUserActionPayload(
                surfaceId = "s1",
                sourceTaskId = "t1",
                componentId = "b1",
                action = "submit",
                values = json.parseToJsonElement("""{"k":"v"}""").jsonObject
            ),
            researchLayout = AGENT_RESEARCH_LAYOUT_TABS
        )
        assertFalse(actionMsg.containsKey("research_layout"))
    }
}
