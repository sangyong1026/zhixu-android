package site.sangyong.zhixu.ui.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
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
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOGS
import site.sangyong.zhixu.data.model.AGENT_A2UI_CATALOG_V4
import site.sangyong.zhixu.data.model.AGENT_A2UI_FEATURES
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentMessagePayloadBuilder
import site.sangyong.zhixu.data.model.AgentUiContextPayload
import site.sangyong.zhixu.data.model.AgentUiContextValidator
import site.sangyong.zhixu.data.model.AgentUserActionPayload
import site.sangyong.zhixu.data.model.AgentWebSourceItem
import site.sangyong.zhixu.data.network.InMemoryAuthStateStore
import site.sangyong.zhixu.data.network.ZhixuNetworkClient

class AgentSurfaceV4Test {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `parses shared v4 DataTable fixture with defaultSort, null-last sorting, and tied highlightBest`() {
        val raw = checkNotNull(javaClass.getResource("/a2ui-data-table.json")).readText()
        val root = json.parseToJsonElement(raw).jsonObject

        val spec = validateV4DataTableSnapshot(root)
        assertNotNull(spec)
        assertEquals("分组均值", spec!!.title)
        assertEquals(3, spec.columns.size)
        assertEquals(3, spec.rows.size)
        assertEquals(A2uiTableSortSpec("score", "desc"), spec.defaultSort)

        // Default sort: score desc -> treatment (95), followup (95), control (75) (stable on ties)
        val defaultRows = sortDataTableRows(spec, spec.defaultSort)
        assertEquals(listOf("treatment", "followup", "control"), defaultRows.map { it.id })

        // Latency asc: followup has null -> MUST stay at end even for asc!
        val latencyAsc = sortDataTableRows(spec, A2uiTableSortSpec("latency", "asc"))
        assertEquals(listOf("treatment", "control", "followup"), latencyAsc.map { it.id })

        // Latency desc: followup has null -> MUST stay at end for desc too!
        val latencyDesc = sortDataTableRows(spec, A2uiTableSortSpec("latency", "desc"))
        assertEquals(listOf("control", "treatment", "followup"), latencyDesc.map { it.id })

        // Tied best highlighting: score max = 95 (treatment & followup), latency min = 100 (treatment only)
        val best = computeBestCellMap(spec)
        assertEquals(setOf("treatment", "followup"), best["score"])
        assertEquals(setOf("treatment"), best["latency"])
        assertNull(best["group"])

        // Also recognized by AgentSurfaceAssembler
        val surface = AgentSurfaceAssembler.declarativeSurfaces(listOf(root)).single()
        assertEquals(AGENT_A2UI_CATALOG_V4, surface.catalogId)
        assertEquals("DataTable", surface.components.single().type)
    }

    @Test
    fun `shared positive ui_context fixtures match AgentMessagePayloadBuilder output and schema`() {
        assertTrue(AGENT_A2UI_CATALOGS.contains(AGENT_A2UI_CATALOG_V4))
        assertTrue(AGENT_A2UI_FEATURES.contains("data_table"))
        assertTrue(AGENT_A2UI_FEATURES.contains("ui_context"))

        val tableFixture = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-ui-context-table.json")).readText()
        ).jsonObject
        val tableCtx = tableFixture["ui_context"]!!.jsonObject
        assertTrue(AgentUiContextValidator.validateJson(tableCtx))

        val builtTable = AgentMessagePayloadBuilder.build(
            instruction = tableFixture["instruction"]!!.jsonPrimitive.content,
            operationId = tableFixture["operation_id"]!!.jsonPrimitive.content,
            conversationId = tableFixture["conversation_id"]!!.jsonPrimitive.content,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            uiContext = AgentUiContextPayload.DataTableRows(
                sourceTaskId = tableCtx["source_task_id"]!!.jsonPrimitive.content,
                surfaceId = tableCtx["surface_id"]!!.jsonPrimitive.content,
                componentId = tableCtx["component_id"]!!.jsonPrimitive.content,
                rowIds = tableCtx["row_ids"]!!.jsonArray.map { it.jsonPrimitive.content }
            )
        )
        assertEquals(tableCtx, builtTable["ui_context"])

        val flowFixture = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-ui-context-flowchart.json")).readText()
        ).jsonObject
        val flowCtx = flowFixture["ui_context"]!!.jsonObject
        assertTrue(AgentUiContextValidator.validateJson(flowCtx))

        val builtFlow = AgentMessagePayloadBuilder.build(
            instruction = flowFixture["instruction"]!!.jsonPrimitive.content,
            operationId = flowFixture["operation_id"]!!.jsonPrimitive.content,
            conversationId = flowFixture["conversation_id"]!!.jsonPrimitive.content,
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            uiContext = AgentUiContextPayload.FlowchartNode(
                sourceTaskId = flowCtx["source_task_id"]!!.jsonPrimitive.content,
                surfaceId = flowCtx["surface_id"]!!.jsonPrimitive.content,
                componentId = flowCtx["component_id"]!!.jsonPrimitive.content,
                nodeId = flowCtx["node_id"]!!.jsonPrimitive.content
            )
        )
        assertEquals(flowCtx, builtFlow["ui_context"])

        // Mutual exclusion: user_action MUST never carry ui_context
        val builtWithUserAction = AgentMessagePayloadBuilder.build(
            instruction = "",
            operationId = "55555555555555555555555555555555",
            conversationId = "22222222222222222222222222222222",
            papers = emptyList(),
            annotations = emptyList(),
            fileIds = emptyList(),
            draftRevision = null,
            slideId = null,
            userAction = AgentUserActionPayload(
                surfaceId = "s1",
                sourceTaskId = "11111111111111111111111111111111",
                componentId = "btn1",
                action = "clarify.submit",
                values = json.parseToJsonElement("""{"k":"v"}""").jsonObject
            ),
            uiContext = AgentUiContextPayload.FlowchartNode(
                sourceTaskId = flowCtx["source_task_id"]!!.jsonPrimitive.content,
                surfaceId = flowCtx["surface_id"]!!.jsonPrimitive.content,
                componentId = flowCtx["component_id"]!!.jsonPrimitive.content,
                nodeId = flowCtx["node_id"]!!.jsonPrimitive.content
            )
        )
        assertFalse(builtWithUserAction.containsKey("ui_context"))
    }

    @Test
    fun `rejects all 12 shared negative fixture cases and parses ui_context error codes`() {
        val cases = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-v4-invalid-cases.json")).readText()
        ).jsonArray
        assertEquals(12, cases.size)

        val fixtureCache = mutableMapOf<String, JsonObject>()
        fun loadBase(name: String): JsonObject = fixtureCache.getOrPut(name) {
            json.parseToJsonElement(
                checkNotNull(javaClass.getResource("/$name")).readText()
            ).jsonObject
        }

        val client = ZhixuNetworkClient(InMemoryAuthStateStore("https://zhixu.sangyong.site"))

        cases.forEach { el ->
            val c = el.jsonObject
            val caseName = c["name"]!!.jsonPrimitive.content
            val fixtureName = c["fixture"]!!.jsonPrimitive.content
            val pointer = c["path"]!!.jsonPrimitive.content
            val value = c["value"]!!
            val rule = c["rule"]!!.jsonPrimitive.content
            val code = c["code"]?.jsonPrimitive?.content

            val mutated = applyJsonPointer(loadBase(fixtureName), pointer, value).jsonObject

            when {
                fixtureName == "a2ui-data-table.json" -> {
                    assertNull("Expected DataTable rejection for: $caseName", validateV4DataTableSnapshot(mutated))
                    assertTrue(
                        "Expected assembler rejection for: $caseName",
                        AgentSurfaceAssembler.declarativeSurfaces(listOf(mutated)).isEmpty()
                    )
                }
                rule == "schema" && mutated.containsKey("ui_context") -> {
                    assertFalse(
                        "Expected ui_context schema rejection for: $caseName",
                        AgentUiContextValidator.validateJson(mutated["ui_context"]!!.jsonObject)
                    )
                }
                rule == "lookup" -> {
                    assertNotNull("Lookup invalid case '$caseName' should provide error code", code)
                }
            }

            if (code != null) {
                val httpStatus = if (code == "ui_context_source_not_found") 404 else if (code == "invalid_ui_context") 422 else 409
                val ex = HttpException(
                    Response.error<String>(
                        httpStatus,
                        """{"code":"$code"}""".toResponseBody("application/json".toMediaType())
                    )
                )
                val parsed = client.parseApiError(ex)
                assertEquals(code, parsed.code)
                assertTrue(parsed.message.isNotBlank())
            }
        }

        // Also verify ui_context_unavailable on HTTP 409
        val exUnavailable = HttpException(
            Response.error<String>(
                409,
                """{"code":"ui_context_unavailable"}""".toResponseBody("application/json".toMediaType())
            )
        )
        val parsedUnavailable = client.parseApiError(exUnavailable)
        assertEquals(409, parsedUnavailable.httpStatus)
        assertEquals("ui_context_unavailable", parsedUnavailable.code)
        assertTrue(parsedUnavailable.message.contains("移除引用"))
    }

    @Test
    fun `capabilities decodes optional a2ui v4 block cleanly while staying backward compatible`() {
        assertTrue(AGENT_A2UI_FEATURES.containsAll(listOf("data_table", "tabs", "timeline", "ui_context")))

        val withA2ui = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{"web_search":{"available":true},"a2ui":{"catalogs":["zhixu.paper.v4"],"features":["data_table","tabs","timeline","ui_context"]}}"""
        )
        assertTrue(withA2ui.webSearchAvailable)
        assertTrue(withA2ui.uiContextAvailable)

        val withoutA2ui = json.decodeFromString(
            AgentCapabilitiesResponse.serializer(),
            """{"web_search":{"available":false}}"""
        )
        assertFalse(withoutA2ui.webSearchAvailable)
        assertFalse(withoutA2ui.uiContextAvailable)
    }

    @Test
    fun `parses Tabs, Accordion, and Timeline shared fixtures and rejects malformed v4 sections`() {
        // 1. Tabs fixture (with inline markdown + formula + points)
        val tabsObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-tabs.json")).readText()
        ).jsonObject
        val tabsSpec = validateV4ResearchSnapshot(tabsObj) as? A2uiSectionGroupSpec
        assertNotNull(tabsSpec)
        assertEquals("Tabs", tabsSpec!!.type)
        assertEquals("model_a", tabsSpec.initialItemId)
        assertEquals(listOf("先查看假设范围"), tabsSpec.items[0].points)
        assertEquals("Tabs", AgentSurfaceAssembler.declarativeSurfaces(listOf(tabsObj)).single().components.single().type)

        // Invalid initialItemId not matching any item
        val badTabs = applyJsonPointer(tabsObj, "/components/0/initialItemId", JsonPrimitive("missing")).jsonObject
        assertNull(validateV4ResearchSnapshot(badTabs))

        // Disallowed \r in section body
        val badTabsBody = applyJsonPointer(tabsObj, "/components/0/items/0/body", JsonPrimitive("line1\rline2")).jsonObject
        assertNull(validateV4ResearchSnapshot(badTabsBody))

        // 2. Accordion fixture (multiline $$ math body)
        val accObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-accordion.json")).readText()
        ).jsonObject
        val accSpec = validateV4ResearchSnapshot(accObj) as? A2uiSectionGroupSpec
        assertNotNull(accSpec)
        assertEquals("Accordion", accSpec!!.type)
        assertEquals("setup", accSpec.initialItemId)
        assertTrue(accSpec.items[0].body.contains("\$\$"))
        assertEquals("Accordion", AgentSurfaceAssembler.declarativeSurfaces(listOf(accObj)).single().components.single().type)

        // 3. Timeline fixture (3 items, ascending years, representativeWork, sourceRefs)
        val tlObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-timeline.json")).readText()
        ).jsonObject
        val tlSpec = validateV4ResearchSnapshot(tlObj) as? A2uiTimelineSpec
        assertNotNull(tlSpec)
        assertEquals(listOf(2017, 2020, 2024), tlSpec!!.items.map { it.year })
        assertEquals("工作 C", tlSpec.items[2].representativeWork)
        assertEquals(listOf("p2-1"), tlSpec.items[2].sourceRefs)
        assertEquals("Timeline", AgentSurfaceAssembler.declarativeSurfaces(listOf(tlObj)).single().components.single().type)

        // Timeline negative: boolean year / duplicate sourceRefs / <3 items rejected
        val badYear = applyJsonPointer(tlObj, "/components/0/items/0/year", JsonPrimitive(true)).jsonObject
        assertNull(validateV4ResearchSnapshot(badYear))
        val badRefs = applyJsonPointer(
            tlObj,
            "/components/0/items/0/sourceRefs",
            JsonArray(listOf(JsonPrimitive("p1-1"), JsonPrimitive("p1-1")))
        ).jsonObject
        assertNull(validateV4ResearchSnapshot(badRefs))
        val tooFewItems = applyJsonPointer(
            tlObj,
            "/components/0/items",
            JsonArray(tlObj["components"]!!.jsonArray[0].jsonObject["items"]!!.jsonArray.take(2))
        ).jsonObject
        assertNull(validateV4ResearchSnapshot(tooFewItems))
    }

    @Test
    fun `allows valid UTF-16 surrogate pair emojis in v4 multiline body and rejects unpaired lone surrogates`() {
        val tabsObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-tabs.json")).readText()
        ).jsonObject

        // Valid surrogate pair emoji (✅ / 📊 / 🔬) must pass Tabs & Accordion validation
        val withEmoji = applyJsonPointer(
            tabsObj,
            "/components/0/items/0/body",
            JsonPrimitive("核心结论 ✅📊：性能提升 **12%**，公式 \$E = mc^2\$。")
        ).jsonObject
        assertNotNull(validateV4ResearchSnapshot(withEmoji))

        // Unpaired lone high surrogate must still be rejected
        val withLoneSurrogate = applyJsonPointer(
            tabsObj,
            "/components/0/items/0/body",
            JsonPrimitive("bad\uD800char")
        ).jsonObject
        assertNull(validateV4ResearchSnapshot(withLoneSurrogate))
    }

    @Test
    fun `resolveTimelineSourceBadges hides general, resolves web sources, and keeps unmatched refs`() {
        val webSources = listOf(
            AgentWebSourceItem(
                id = "web_1",
                url = "https://arxiv.org/abs/1706.03762",
                title = "Attention Is All You Need",
                readCharacters = 1200,
                totalCharacters = 3000,
                partial = true,
                reused = false,
                excerpt = "",
                retrievedAt = 1.0
            ),
            AgentWebSourceItem(
                id = "web_blank",
                url = "https://example.org/docs/roadmap",
                title = "   ",
                readCharacters = 500,
                totalCharacters = 500,
                partial = false,
                reused = false,
                excerpt = "",
                retrievedAt = 2.0
            )
        ).associateBy { it.id }

        val badges = resolveTimelineSourceBadges(
            sourceRefs = listOf("general", " GENERAL ", "web_1", "web_blank", "p1-1", ""),
            webSourcesById = webSources
        )

        assertEquals(
            listOf(
                TimelineSourceBadge(
                    refId = "web_1",
                    label = "Attention Is All You Need",
                    url = "https://arxiv.org/abs/1706.03762"
                ),
                TimelineSourceBadge(
                    refId = "web_blank",
                    label = "example.org",
                    url = "https://example.org/docs/roadmap"
                ),
                TimelineSourceBadge(
                    refId = "p1-1",
                    label = "来源 p1-1",
                    url = null
                )
            ),
            badges
        )
    }

    @Test
    fun `timelineHasExternalSourceRefs detects non-general timeline references only`() {
        val timelineObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-timeline.json")).readText()
        ).jsonObject

        val generalOnly = applyJsonPointer(
            applyJsonPointer(
                applyJsonPointer(timelineObj, "/components/0/items/0/sourceRefs", JsonArray(listOf(JsonPrimitive("general")))),
                "/components/0/items/1/sourceRefs",
                JsonArray(listOf(JsonPrimitive("general")))
            ),
            "/components/0/items/2/sourceRefs",
            JsonArray(listOf(JsonPrimitive("GENERAL")))
        ).jsonObject

        val generalSurfaces = AgentSurfaceAssembler.declarativeSurfaces(listOf(generalOnly))
        assertFalse(timelineHasExternalSourceRefs(generalSurfaces))

        val externalSurfaces = AgentSurfaceAssembler.declarativeSurfaces(listOf(timelineObj))
        assertTrue(timelineHasExternalSourceRefs(externalSurfaces))

        val tableObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-data-table.json")).readText()
        ).jsonObject
        val tableSurfaces = AgentSurfaceAssembler.declarativeSurfaces(listOf(tableObj))
        assertFalse(timelineHasExternalSourceRefs(tableSurfaces))
    }

    private fun applyJsonPointer(root: JsonElement, pointer: String, value: JsonElement): JsonElement {
        val tokens = pointer.removePrefix("/").split("/")
        return setAtTokens(root, tokens, 0, value)
    }

    private fun setAtTokens(
        node: JsonElement,
        tokens: List<String>,
        idx: Int,
        value: JsonElement
    ): JsonElement {
        val key = tokens[idx]
        val isLast = idx == tokens.lastIndex
        return when (node) {
            is JsonObject -> {
                val updatedChild = if (isLast) {
                    value
                } else {
                    setAtTokens(node[key] ?: JsonObject(emptyMap()), tokens, idx + 1, value)
                }
                JsonObject(node + (key to updatedChild))
            }
            is JsonArray -> {
                val arrIdx = key.toInt()
                val mutable = node.toMutableList()
                mutable[arrIdx] = if (isLast) {
                    value
                } else {
                    setAtTokens(mutable[arrIdx], tokens, idx + 1, value)
                }
                JsonArray(mutable)
            }
            else -> node
        }
    }
}
