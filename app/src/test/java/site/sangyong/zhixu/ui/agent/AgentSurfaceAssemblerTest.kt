package site.sangyong.zhixu.ui.agent

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.model.AgentDraftDto
import site.sangyong.zhixu.data.model.AgentHistoryDto
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentSurfaceStatusItem
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentTurnDto
import site.sangyong.zhixu.data.network.InMemoryAuthStateStore
import site.sangyong.zhixu.data.network.ZhixuNetworkClient

class AgentSurfaceAssemblerTest {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    @Test
    fun `replays a backend surface from SSE and history without duplicate cards`() {
        val payload = checkNotNull(javaClass.getResource("/a2ui-clarify.json")).readText()
        val network = ZhixuNetworkClient(InMemoryAuthStateStore("https://zhixu.sangyong.site"))
        val event = network.parseSsePayload("a2ui", payload) as AgentSseEvent.SurfaceUpdate
        val history = json.decodeFromString<AgentTurnDto>(
            """{"id":"demo_task","summary":"请选择讲述方式","a2ui_surfaces":[$payload]}"""
        )
        assertEquals(12, event.id)
        val surface = AgentSurfaceAssembler.declarativeSurfaces(
            history.a2uiSurfaces,
            mapOf(event.surfaceId to event.payload)
        ).single()
        assertEquals("demo_task_clarify", surface.surfaceId)
        assertEquals("Row", surface.components[1].type)

        val stale = JsonObject(event.payload + ("id" to JsonPrimitive(11)) - "components")
        val recovered = AgentSurfaceAssembler.declarativeSurfaces(
            history.a2uiSurfaces,
            mapOf(event.surfaceId to stale)
        ).single()
        assertEquals(surface, recovered)
    }

    @Test
    fun `builds polymorphic surface blocks with draft cover thumbnail and A2UI surfaces`() {
        val output = json.parseToJsonElement(
            """
            {
              "reply": "已完成分析与文稿设计。",
              "artifacts": [
                {"id": "art_1", "name": "chart.png", "size": 1024, "url": "/api/agent/files/art_1"}
              ],
              "web_sources": [
                {"id": "ws_1", "url": "https://example.org/paper", "title": "Paper", "read_characters": 300, "total_characters": 500}
              ],
              "general_steps": [
                {"id": "step_1", "tool": "python", "label": "绘制图表", "state": "done", "duration": 1.2}
              ],
              "a2ui_surfaces": [
                {
                  "surfaceId": "card_metrics",
                  "catalogId": "zhixu.paper.v1",
                  "components": [
                    {"id": "m1", "type": "Metric", "label": "准确率", "value": "94.2%"}
                  ]
                }
              ]
            }
            """.trimIndent()
        ) as JsonObject

        val task = AgentTaskDto(
            id = "task_1",
            kind = "chat",
            state = "answered",
            stage = "done",
            output = output
        )
        val draft = AgentDraftDto(
            draftId = "draft_99",
            revision = "rev_1",
            title = "实验总结报告"
        )
        val liveSurfaces = mapOf(
            "live_card" to json.parseToJsonElement(
                """{"surfaceId":"live_card","components":[{"id":"btn1","type":"Button","label":"深入分析","action":"send_prompt","prompt":"继续深入"}]}"""
            ) as JsonObject
        )

        val blocks = AgentSurfaceAssembler.buildBlocks(
            task = task,
            effectiveState = null,
            streamingReply = "",
            draft = draft,
            outline = null,
            history = AgentHistoryDto(canUndo = true, canRedo = false),
            baseUrl = "https://zhixu.sangyong.site/",
            liveSurfaces = liveSurfaces
        )

        assertTrue(blocks[0] is AgentSurfaceBlock.ExecutionTrace)
        assertTrue(blocks[1] is AgentSurfaceBlock.MarkdownProse)
        assertTrue(blocks[2] is AgentSurfaceBlock.ArtifactDeck)
        assertTrue(blocks[3] is AgentSurfaceBlock.WebSourcesStrip)

        val draftBlock = blocks[4] as AgentSurfaceBlock.PresentationDraftSurface
        assertEquals(
            "https://zhixu.sangyong.site/api/studio/items/draft/draft_99/thumbnail",
            draftBlock.coverUrl
        )

        val surfaces = blocks.filterIsInstance<AgentSurfaceBlock.DeclarativeSurface>()
        assertEquals(2, surfaces.size)
        assertEquals("card_metrics", surfaces[0].surfaceId)
        assertEquals("Metric", surfaces[0].components[0].type)
        assertEquals("live_card", surfaces[1].surfaceId)
        assertEquals("Button", surfaces[1].components[0].type)
    }

    @Test
    fun `ignores unsupported catalog ids and prefers newer live surface ids`() {
        val persisted = listOf(
            json.parseToJsonElement(
                """{"id":5,"surfaceId":"s_valid","catalogId":"zhixu.paper.v1","components":[{"id":"t1","type":"Text","text":"旧指标"}]}"""
            ),
            json.parseToJsonElement(
                """{"id":6,"surfaceId":"s_unknown","catalogId":"unknown.v9","components":[{"id":"t2","type":"Text","text":"未知协议"}]}"""
            )
        )

        val staleLive = mapOf(
            "s_valid" to (json.parseToJsonElement(
                """{"id":4,"surfaceId":"s_valid","catalogId":"zhixu.paper.v1","components":[{"id":"t1","type":"Text","text":"过时推送"}]}"""
            ) as JsonObject)
        )
        val withStale = AgentSurfaceAssembler.declarativeSurfaces(persisted, staleLive)
        assertEquals(1, withStale.size)
        assertEquals("旧指标", withStale[0].components[0].props["text"]?.toString()?.trim('"'))

        val newerLive = mapOf(
            "s_valid" to (json.parseToJsonElement(
                """{"id":8,"surfaceId":"s_valid","catalogId":"zhixu.paper.v1","components":[{"id":"t1","type":"Text","text":"最新指标"}]}"""
            ) as JsonObject)
        )
        val withNewer = AgentSurfaceAssembler.declarativeSurfaces(persisted, newerLive)
        assertEquals(1, withNewer.size)
        assertEquals("最新指标", withNewer[0].components[0].props["text"]?.toString()?.trim('"'))
    }

    @Test
    fun `parses and validates v2 form fixture matching user_action and code point rules`() {
        val formRaw = checkNotNull(javaClass.getResource("/a2ui-form.json")).readText()
        val actionRaw = checkNotNull(javaClass.getResource("/a2ui-user-action.json")).readText()
        val formJson = json.parseToJsonElement(formRaw).jsonObject
        val expectedAction = json.parseToJsonElement(actionRaw).jsonObject
        val expectedUa = expectedAction["user_action"]!!.jsonObject

        val surface = AgentSurfaceAssembler.declarativeSurfaces(listOf(formJson)).single()
        assertEquals("zhixu.paper.v2", surface.catalogId)
        val fields = extractFormFields(surface.components)
        assertEquals(3, fields.size)
        assertNull(parseSubmittedState(surface.dataModel))

        // Skipped history replay must NOT populate default RadioGroup value as a submitted answer
        assertTrue(initialFormValues(fields, submitted = null, isInteractive = false).isEmpty())

        // Interactive initialization picks up RadioGroup defaultValue
        val defaults = initialFormValues(fields, submitted = null, isInteractive = true)
        assertEquals("by_method", defaults["structure"])

        val collectFields = listOf("dimensions", "structure", "note")
        // Incomplete: minSelect=1 not met yet
        assertFalse(validateFormValues(fields, collectFields, defaults).isValid)

        // Exact fixture values produce identical user_action values & instruction
        val validDraft = defaults + mapOf(
            "dimensions" to listOf("methods", "ablation"),
            "note" to " 控制在 10 页内 "
        )
        val result = validateFormValues(fields, collectFields, validDraft)
        assertTrue(result.isValid)
        assertEquals(expectedUa["values"]!!.jsonObject, result.normalizedValues)
        assertEquals(expectedAction["instruction"]!!.jsonPrimitive.content, result.previewInstruction)

        // 200 emoji code points PASS; 201 FAIL
        val emoji200 = "\uD83D\uDE00".repeat(200)
        val emoji201 = "\uD83D\uDE00".repeat(201)
        assertTrue(validateFormValues(fields, collectFields, validDraft + ("note" to emoji200)).isValid)
        val fail201 = validateFormValues(fields, collectFields, validDraft + ("note" to emoji201))
        assertFalse(fail201.isValid)
        assertTrue(fail201.fieldErrors.containsKey("note"))

        // Trailing or embedded newline / tab / C1 / line-paragraph separators must fail BEFORE trim
        listOf("ok\n", "ok\r", "ok\t", "ok\u0085", "ok\u2028", "ok\u2029").forEach { bad ->
            val badRes = validateFormValues(fields, collectFields, validDraft + ("note" to bad))
            assertFalse("Expected control char rejection for $bad", badRes.isValid)
            assertTrue(badRes.fieldErrors.containsKey("note"))
        }
    }

    @Test
    fun `submitted REST v2 form snapshot beats same-id live SSE frame without submitted`() {
        val sseBlank = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-form.json")).readText()
        ).jsonObject
        val restSubmitted = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-form-submitted.json")).readText()
        ).jsonObject
        val surfaceId = restSubmitted["surfaceId"]!!.jsonPrimitive.content

        val merged = AgentSurfaceAssembler.declarativeSurfaces(
            persisted = listOf(restSubmitted),
            live = mapOf(surfaceId to sseBlank)
        ).single()

        val submitted = parseSubmittedState(merged.dataModel)
        assertNotNull(submitted)
        assertEquals("bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", submitted!!.acceptedTaskId)
        val fields = extractFormFields(merged.components)
        val replayValues = initialFormValues(fields, submitted = submitted, isInteractive = false)
        assertEquals(listOf("methods", "ablation"), replayValues["dimensions"])
        assertEquals("by_method", replayValues["structure"])
        assertEquals("控制在 10 页内", replayValues["note"])
    }

    @Test
    fun `parses v2 chart fixture and handles zero, negative, mixed, and single-point scales`() {
        val chartObj = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-chart.json")).readText()
        ).jsonObject
        val surface = AgentSurfaceAssembler.declarativeSurfaces(listOf(chartObj)).single()
        assertEquals("zhixu.paper.v2", surface.catalogId)

        val chartNode = surface.components.first { it.type == "Chart" }
        val spec = parseChartSpec(chartNode.props)
        assertNotNull(spec)
        assertEquals("bar", spec!!.chartType)
        assertEquals(listOf("Control", "Treatment"), spec.xLabels)
        assertEquals(2, spec.series.size)

        val zeroScale = computeChartScale("bar", listOf(A2uiChartSeries("s", listOf(0.0, 0.0), "accent")))
        assertEquals(0.0, zeroScale.minVal, 1e-6)
        assertEquals(1.0, zeroScale.maxVal, 1e-6)

        val negScale = computeChartScale("bar", listOf(A2uiChartSeries("s", listOf(-10.0, -5.0), "accent")))
        assertEquals(0.0, negScale.maxVal, 1e-6)
        assertEquals(0f, negScale.zeroRatioFromTop, 1e-4f)

        val mixedScale = computeChartScale("line", listOf(A2uiChartSeries("s", listOf(-10.0, 10.0), "green")))
        assertTrue(mixedScale.zeroRatioFromTop in 0.45f..0.55f)

        // Length mismatch rejected
        val invalidProps = json.parseToJsonElement(
            """{"id":"c","type":"Chart","chartType":"bar","title":"T","xLabels":["A","B"],"series":[{"name":"S","values":[1]}]}"""
        ).jsonObject
        assertNull(parseChartSpec(invalidProps))

        // Supports 2 independent Chart components (different units) in one v2 surface
        val dualChartSurfaceObj = json.parseToJsonElement(
            """
            {
              "id": 18,
              "type": "createSurface",
              "surfaceId": "dual_chart_surface",
              "catalogId": "zhixu.paper.v2",
              "components": [
                {"id": "summary", "type": "Text", "variant": "title", "text": "分析成果"},
                {
                  "id": "chart_1",
                  "type": "Chart",
                  "chartType": "bar",
                  "title": "score 分组均值对比",
                  "xLabels": ["Control", "Treatment"],
                  "series": [{"name": "score均值", "values": [75.0, 95.0], "tone": "accent"}],
                  "unit": "分",
                  "showValues": true
                },
                {
                  "id": "chart_2",
                  "type": "Chart",
                  "chartType": "bar",
                  "title": "latency_ms 分组均值对比",
                  "xLabels": ["Control", "Treatment"],
                  "series": [{"name": "延迟均值", "values": [130.0, 100.0], "tone": "green"}],
                  "unit": "ms",
                  "showValues": true
                }
              ],
              "dataModel": {}
            }
            """.trimIndent()
        ).jsonObject
        val dualSurface = AgentSurfaceAssembler.declarativeSurfaces(listOf(dualChartSurfaceObj)).single()
        val charts = dualSurface.components.filter { it.type == "Chart" }.mapNotNull { parseChartSpec(it.props) }
        assertEquals(2, charts.size)
        assertEquals("分", charts[0].unit)
        assertEquals("ms", charts[1].unit)
    }

    @Test
    fun `resolves editorial chart bar tones and nice axis ticks across single and multi-series`() {
        // Single-series 2-bar dual charts get contrasting Stone+Red (chart 0) and Stone+Green (chart 1)
        val twoBarSpec = A2uiChartSpec(
            chartType = "bar",
            title = "score 均值对比",
            xLabels = listOf("Control", "Treatment"),
            series = listOf(A2uiChartSeries("score", listOf(75.0, 95.0), "accent")),
            unit = "分",
            showValues = true
        )
        assertEquals(ChartBarTone.STONE, resolveBarTone(twoBarSpec, seriesIndex = 0, categoryIndex = 0, chartIndex = 0))
        assertEquals(ChartBarTone.ACCENT, resolveBarTone(twoBarSpec, seriesIndex = 0, categoryIndex = 1, chartIndex = 0))
        assertEquals(ChartBarTone.STONE, resolveBarTone(twoBarSpec, seriesIndex = 0, categoryIndex = 0, chartIndex = 1))
        assertEquals(ChartBarTone.GREEN, resolveBarTone(twoBarSpec, seriesIndex = 0, categoryIndex = 1, chartIndex = 1))

        val scoreScale = computeChartScale("bar", twoBarSpec.series)
        assertEquals(120.0, scoreScale.maxVal, 1e-6)
        val latencyScale = computeChartScale("bar", listOf(A2uiChartSeries("latency", listOf(130.0, 100.0), "accent")))
        assertEquals(150.0, latencyScale.maxVal, 1e-6)

        // Single-series 3-bar progression: Stone -> Accent -> Green
        val threeBarSpec = A2uiChartSpec(
            chartType = "bar",
            title = "ablation",
            xLabels = listOf("Baseline", "+SoftKD", "+Distill+T"),
            series = listOf(A2uiChartSeries("Acc", listOf(86.4, 89.8, 92.5), "accent")),
            unit = "%",
            showValues = true
        )
        assertEquals(ChartBarTone.STONE, resolveBarTone(threeBarSpec, seriesIndex = 0, categoryIndex = 0))
        assertEquals(ChartBarTone.ACCENT, resolveBarTone(threeBarSpec, seriesIndex = 0, categoryIndex = 1))
        assertEquals(ChartBarTone.GREEN, resolveBarTone(threeBarSpec, seriesIndex = 0, categoryIndex = 2))

        // Multi-series 2x3 mockup layout with duplicate tones: Series 0 Stone, Series 1 Accent -> Green on final bar
        val mockupMultiSpec = A2uiChartSpec(
            chartType = "bar",
            title = "ablation",
            xLabels = listOf("Baseline", "+SoftKD", "+Distill+T"),
            series = listOf(
                A2uiChartSeries("Base", listOf(82.0, 84.0, 86.0), "accent"),
                A2uiChartSeries("Ours", listOf(86.4, 89.8, 92.5), "accent")
            ),
            unit = "%",
            showValues = true
        )
        assertEquals(ChartBarTone.STONE, resolveBarTone(mockupMultiSpec, seriesIndex = 0, categoryIndex = 0))
        assertEquals(ChartBarTone.STONE, resolveBarTone(mockupMultiSpec, seriesIndex = 0, categoryIndex = 2))
        assertEquals(ChartBarTone.ACCENT, resolveBarTone(mockupMultiSpec, seriesIndex = 1, categoryIndex = 0))
        assertEquals(ChartBarTone.ACCENT, resolveBarTone(mockupMultiSpec, seriesIndex = 1, categoryIndex = 1))
        assertEquals(ChartBarTone.GREEN, resolveBarTone(mockupMultiSpec, seriesIndex = 1, categoryIndex = 2))
    }

    @Test
    fun `parses valid v3 flowchart fixtures and discards whole surface on trailing newline or bad topology`() {
        listOf("/a2ui-flowchart-loopback.json", "/a2ui-flowchart-decision.json").forEach { resPath ->
            val rawObj = json.parseToJsonElement(
                checkNotNull(javaClass.getResource(resPath)).readText()
            ).jsonObject
            val surface = AgentSurfaceAssembler.declarativeSurfaces(listOf(rawObj)).single()
            assertEquals("zhixu.paper.v3", surface.catalogId)
            val flowNode = surface.components.single { it.type == "Flowchart" }
            val spec = parseAndValidateFlowchartSpec(flowNode.props)
            assertNotNull("Expected valid spec for $resPath", spec)
            val layout = computeFlowchartLayout(spec!!)
            assertEquals(6, layout.layers.flatten().size)
            assertEquals(1, layout.layers[0].size)
            assertEquals("start", layout.layers[0][0].kind)
            assertTrue(buildFlowchartAccessibilitySummary(spec, layout).contains(spec.title))
        }

        val loopFixture = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-flowchart-loopback.json")).readText()
        ).jsonObject

        // Negative case 1: surfaceId with trailing newline discards entire v3 card (even buttons!)
        val badSurfaceId = JsonObject(loopFixture + ("surfaceId" to JsonPrimitive("demo_task_flowchart_loop\n")))
        assertTrue(AgentSurfaceAssembler.declarativeSurfaces(listOf(badSurfaceId)).isEmpty())

        // Negative case 2: node id with trailing newline discards entire v3 card
        val flowProps = loopFixture["components"]!!.let { arr ->
            (arr as kotlinx.serialization.json.JsonArray)[1].jsonObject
        }
        val origNodes = (flowProps["nodes"] as kotlinx.serialization.json.JsonArray)
        val badNode0 = JsonObject(origNodes[0].jsonObject + ("id" to JsonPrimitive("input_kg\n")))
        val badNodesArr = kotlinx.serialization.json.JsonArray(listOf(badNode0) + origNodes.drop(1))
        val badFlowComp = JsonObject(flowProps + ("nodes" to badNodesArr))
        val badSurfaceNodeId = JsonObject(
            loopFixture + (
                "components" to kotlinx.serialization.json.JsonArray(
                    listOf((loopFixture["components"] as kotlinx.serialization.json.JsonArray)[0], badFlowComp)
                )
            )
        )
        assertTrue(AgentSurfaceAssembler.declarativeSurfaces(listOf(badSurfaceNodeId)).isEmpty())

        // Topology negative cases on parseAndValidateFlowchartSpec directly:
        // 1) Missing unique start node (2 starts)
        val twoStarts = JsonObject(
            flowProps + ("nodes" to json.parseToJsonElement(
                """[
                  {"id":"a","label":"A","kind":"start"},
                  {"id":"b","label":"B","kind":"start"}
                ]"""
            )) + ("edges" to json.parseToJsonElement("""[{"from":"a","to":"b","kind":"normal"}]"""))
        )
        assertNull(parseAndValidateFlowchartSpec(twoStarts))

        // 2) Forward cycle (non-loopback)
        val fwdCycle = json.parseToJsonElement(
            """{
              "id":"fc","type":"Flowchart","title":"Cycle",
              "nodes":[
                {"id":"s","label":"Start","kind":"start"},
                {"id":"a","label":"A","kind":"step"},
                {"id":"b","label":"B","kind":"step"}
              ],
              "edges":[
                {"from":"s","to":"a","kind":"normal"},
                {"from":"a","to":"b","kind":"normal"},
                {"from":"b","to":"a","kind":"normal"}
              ]
            }"""
        ).jsonObject
        assertNull(parseAndValidateFlowchartSpec(fwdCycle))

        // 3) Unreachable island node from start
        val island = json.parseToJsonElement(
            """{
              "id":"fc","type":"Flowchart","title":"Island",
              "nodes":[
                {"id":"s","label":"Start","kind":"start"},
                {"id":"a","label":"A","kind":"step"},
                {"id":"b","label":"Unreachable","kind":"end"}
              ],
              "edges":[
                {"from":"s","to":"a","kind":"normal"}
              ]
            }"""
        ).jsonObject
        assertNull(parseAndValidateFlowchartSpec(island))

        // 4) Loopback targeting non-ancestor sibling node
        val badLoopback = json.parseToJsonElement(
            """{
              "id":"fc","type":"Flowchart","title":"BadLoop",
              "nodes":[
                {"id":"s","label":"Start","kind":"start"},
                {"id":"a","label":"BranchA","kind":"step"},
                {"id":"b","label":"BranchB","kind":"step"}
              ],
              "edges":[
                {"from":"s","to":"a","kind":"branch"},
                {"from":"s","to":"b","kind":"branch"},
                {"from":"a","to":"b","kind":"loopback"}
              ]
            }"""
        ).jsonObject
        assertNull(parseAndValidateFlowchartSpec(badLoopback))

        // 5) Self-loop
        val selfLoop = json.parseToJsonElement(
            """{
              "id":"fc","type":"Flowchart","title":"SelfLoop",
              "nodes":[
                {"id":"s","label":"Start","kind":"start"},
                {"id":"a","label":"StepA","kind":"end"}
              ],
              "edges":[
                {"from":"s","to":"a","kind":"normal"},
                {"from":"a","to":"a","kind":"loopback"}
              ]
            }"""
        ).jsonObject
        assertNull(parseAndValidateFlowchartSpec(selfLoop))
    }

    @Test
    fun `splits bare math sub and superscripts cleanly without mangling identifiers`() {
        val sample = "判别器损失L_D = L_kgc + w_j^i + s^-_{i,j}，权重 exp(τ·s⁻_{i,j})/Σexp(τ·s⁻_{i,k}) 与 x′_{t}，并比较 latency_ms 与 DB15K/MKG-W"
        val parts = splitBareMathParts(sample)
        val vars = parts.filterIsInstance<BareMathPart.Variable>()
        assertEquals(7, vars.size)
        assertEquals(BareMathPart.Variable("L", "", listOf('_' to "D")), vars[0])
        assertEquals(BareMathPart.Variable("L", "", listOf('_' to "kgc")), vars[1])
        assertEquals(BareMathPart.Variable("w", "", listOf('_' to "j", '^' to "i")), vars[2])
        assertEquals(BareMathPart.Variable("s", "", listOf('^' to "-", '_' to "i,j")), vars[3])
        assertEquals(BareMathPart.Variable("s", "⁻", listOf('_' to "i,j")), vars[4])
        assertEquals(BareMathPart.Variable("s", "⁻", listOf('_' to "i,k")), vars[5])
        assertEquals(BareMathPart.Variable("x", "′", listOf('_' to "t")), vars[6])

        val untouched = splitBareMathParts("latency_ms a2ui_flowchart DB15K MKG-W")
        assertTrue(untouched.none { it is BareMathPart.Variable })
    }

    @Test
    fun `reduces surfaceStatus skeletons, replaces same surfaceId, and clears on discarded or completion`() {
        val runningTask = AgentTaskDto(
            id = "task_stream",
            kind = "chat",
            state = "running",
            stage = "replying"
        )

        var statuses = emptyMap<String, AgentSurfaceStatusItem>()
        val liveSurfaces = mutableMapOf<String, JsonObject>()

        // 1) Initial generic Card -> Timeline upgrade + validating on same surfaceId
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses,
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(10, "task_stream_research", "Card", "building", "正在组织结构化卡片…")
        )
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses,
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(11, "task_stream_research", "Timeline", "validating", "正在核对时间轴…")
        )
        // Stale lower-id event must be ignored
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses,
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(9, "task_stream_research", "Card", "building", "旧提示")
        )
        // Secondary skeleton for flowchart
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses,
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(12, "task_stream_flowchart", "Flowchart", "building", "")
        )

        val blocksWhileBuilding = AgentSurfaceAssembler.buildBlocks(
            task = runningTask,
            effectiveState = null,
            streamingReply = "大模型演进历程：",
            draft = null,
            outline = null,
            history = AgentHistoryDto(),
            baseUrl = "https://zhixu.sangyong.site",
            liveSurfaces = liveSurfaces,
            liveSurfaceStatuses = statuses
        )
        val skeletons = blocksWhileBuilding.filterIsInstance<AgentSurfaceBlock.SurfaceSkeleton>()
        assertEquals(2, skeletons.size)
        assertEquals("Timeline", skeletons[0].componentType)
        assertEquals("validating", skeletons[0].state)
        assertEquals("Flowchart", skeletons[1].componentType)

        // 2) Receiving createSurface for task_stream_research hides its skeleton and keeps flowchart skeleton;
        //    even if a late/stale building event arrives for that ID, createSurface wins.
        val timelineSnapshot = json.parseToJsonElement(
            checkNotNull(javaClass.getResource("/a2ui-timeline.json")).readText()
        ).jsonObject
        val withMatchingSurfaceId = JsonObject(
            timelineSnapshot +
                ("id" to JsonPrimitive(14)) +
                ("surfaceId" to JsonPrimitive("task_stream_research"))
        )
        liveSurfaces["task_stream_research"] = withMatchingSurfaceId
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses - "task_stream_research",
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(13, "task_stream_research", "Timeline", "building", "滞后状态")
        )

        // 3) Flowchart gets discarded
        statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            statuses,
            liveSurfaces,
            AgentSseEvent.SurfaceStatus(15, "task_stream_flowchart", "Flowchart", "discarded", "")
        )

        val blocksAfterResolve = AgentSurfaceAssembler.buildBlocks(
            task = runningTask,
            effectiveState = null,
            streamingReply = "大模型演进历程：",
            draft = null,
            outline = null,
            history = AgentHistoryDto(),
            baseUrl = "https://zhixu.sangyong.site",
            liveSurfaces = liveSurfaces,
            liveSurfaceStatuses = statuses
        )
        assertTrue(blocksAfterResolve.none { it is AgentSurfaceBlock.SurfaceSkeleton })
        val realSurfaces = blocksAfterResolve.filterIsInstance<AgentSurfaceBlock.DeclarativeSurface>()
        assertEquals(1, realSurfaces.size)
        assertEquals("task_stream_research", realSurfaces[0].surfaceId)

        // 4) Non-running tasks never show skeletons even if a status map entry remains
        val finishedTask = runningTask.copy(state = "cancelled", stage = "cancelled")
        val blocksAfterComplete = AgentSurfaceAssembler.buildBlocks(
            task = finishedTask,
            effectiveState = null,
            streamingReply = "已生成前两段",
            draft = null,
            outline = null,
            history = AgentHistoryDto(),
            baseUrl = "https://zhixu.sangyong.site",
            liveSurfaces = emptyMap(),
            liveSurfaceStatuses = mapOf(
                "task_stream_summary" to AgentSurfaceStatusItem(20, "task_stream_summary", "Chart", "building", "")
            )
        )
        assertTrue(blocksAfterComplete.none { it is AgentSurfaceBlock.SurfaceSkeleton })
    }
}
