package site.sangyong.zhixu

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import site.sangyong.zhixu.core.theme.DarkZhixuPalette
import site.sangyong.zhixu.core.theme.LightZhixuPalette
import site.sangyong.zhixu.core.util.containsDisallowedUnicodeControl
import site.sangyong.zhixu.core.util.extractUrlHost
import site.sangyong.zhixu.core.util.formatFixed2Trimmed
import site.sangyong.zhixu.core.util.formatScientific2
import site.sangyong.zhixu.core.util.parseStrictSafeJsonNumber
import site.sangyong.zhixu.core.util.unicodeCodePointLength
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.network.ZhixuSseParser
import site.sangyong.zhixu.ui.agent.AgentMarkdownParser
import site.sangyong.zhixu.ui.agent.AgentPageRangeParser
import site.sangyong.zhixu.ui.agent.AgentSurfaceAssembler
import site.sangyong.zhixu.ui.agent.BareMathPart
import site.sangyong.zhixu.ui.agent.MarkdownBlock
import site.sangyong.zhixu.ui.agent.computeChartScale
import site.sangyong.zhixu.ui.agent.computeFlowchartLayout
import site.sangyong.zhixu.ui.agent.parseAndValidateFlowchartSpec
import site.sangyong.zhixu.ui.agent.parseChartSpec
import site.sangyong.zhixu.ui.agent.splitBareMathParts
import site.sangyong.zhixu.ui.agent.validateV4ResearchSnapshot

class SharedCoreKmpTest {

    @Test
    fun kmpUtilsHandleUrlsUnicodeSafeJsonNumbersAndFormatting() {
        assertEquals("arxiv.org", extractUrlHost("https://arxiv.org/abs/1706.03762"))
        assertEquals("example.org", extractUrlHost("http://user@example.org:8080/path?q=1"))

        assertEquals(2, unicodeCodePointLength("\uD83D\uDE00\uD83D\uDCCA"))
        assertFalse(containsDisallowedUnicodeControl("正常中文 ✅"))
        assertTrue(containsDisallowedUnicodeControl("bad\uD800char"))
        assertTrue(containsDisallowedUnicodeControl("line1\nline2", allowNewline = false))
        assertFalse(containsDisallowedUnicodeControl("line1\nline2", allowNewline = true))

        assertNotNull(parseStrictSafeJsonNumber("9007199254740991"))
        assertNotNull(parseStrictSafeJsonNumber("-9007199254740991"))
        assertNull(parseStrictSafeJsonNumber("9007199254740992"))
        assertNull(parseStrictSafeJsonNumber("-9007199254740992"))
        assertNull(parseStrictSafeJsonNumber("9007199254740991.5"))
        assertEquals(75.5, parseStrictSafeJsonNumber("75.5")!!.first)

        assertEquals("75", formatFixed2Trimmed(75.0))
        assertEquals("75.5", formatFixed2Trimmed(75.5))
        assertEquals("75.25", formatFixed2Trimmed(75.254))
        assertEquals("1.25e+06", formatScientific2(1_250_000.0))
    }

    @Test
    fun sseParserParsesStreamingEventsCrossPlatform() {
        val status = ZhixuSseParser.parsePayload(
            type = "surface_status",
            data = """{"id":12,"type":"surfaceStatus","surfaceId":"t1_research","componentType":"Timeline","state":"building","label":"正在整理时间轴…"}"""
        ) as? AgentSseEvent.SurfaceStatus
        assertEquals(
            AgentSseEvent.SurfaceStatus(12, "t1_research", "Timeline", "building", "正在整理时间轴…"),
            status
        )
        assertEquals(12, status?.numericEventId)

        val delta = ZhixuSseParser.parsePayload(null, """{"id":13,"type":"delta","text":"演进"}""")
        assertEquals(AgentSseEvent.Delta(13, "演进"), delta)
    }

    @Test
    fun markdownAndPageRangeParsersRunInCommonTest() {
        assertEquals(listOf(1, 2, 3, 5), AgentPageRangeParser.parse("1-3, 5", 10).getOrThrow())
        val blocks = AgentMarkdownParser.parse("# 标题\n\n| A | B |\n|---|---|\n| 1 | 2 |")
        assertEquals(2, blocks.size)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertTrue(blocks[1] is MarkdownBlock.TableBlock)

        val vars = splitBareMathParts("L_D = w_j^i").filterIsInstance<BareMathPart.Variable>()
        assertEquals(2, vars.size)
    }

    @Test
    fun a2uiV2V3V4SpecsAndThemePalettesRunInCommonTest() {
        assertFalse(LightZhixuPalette.isDark)
        assertTrue(DarkZhixuPalette.isDark)

        val chartObj = Json.parseToJsonElement(
            """{"title":"准确率对比","chartType":"bar","unit":"%","xLabels":["Baseline","Ours"],"series":[{"name":"Top-1","values":[72.4,81.6]}]}"""
        ).jsonObject
        val chartSpec = parseChartSpec(chartObj)
        assertNotNull(chartSpec)
        val scale = computeChartScale(chartSpec.chartType, chartSpec.series)
        assertTrue(scale.maxVal >= 81.6)

        val flowObj = Json.parseToJsonElement(
            """{"title":"推理流程","nodes":[{"id":"n1","label":"输入","kind":"start","tone":"neutral"},{"id":"n2","label":"输出","kind":"end","tone":"accent"}],"edges":[{"from":"n1","to":"n2"}]}"""
        ).jsonObject
        val flowSpec = parseAndValidateFlowchartSpec(flowObj)
        assertNotNull(flowSpec)
        assertEquals(2, computeFlowchartLayout(flowSpec).layers.size)

        val timelineSurface = Json.parseToJsonElement(
            """{"id":1,"type":"createSurface","surfaceId":"t1_research","catalogId":"zhixu.paper.v4","dataModel":{},"components":[{"id":"tl_1","type":"Timeline","title":"演进脉络","items":[{"id":"m1","year":2017,"title":"Transformer","summary":"提出自注意力机制。","sourceRefs":["web_1"]},{"id":"m2","year":2020,"title":"GPT-3","summary":"验证大规模上下文学习。","sourceRefs":["web_2"]},{"id":"m3","year":2024,"title":"多模态代理","summary":"结合检索与结构化视图。","sourceRefs":["web_3"]}]}]}"""
        ).jsonObject
        assertNotNull(validateV4ResearchSnapshot(timelineSurface))

        val statuses = AgentSurfaceAssembler.reduceSurfaceStatus(
            currentStatuses = emptyMap(),
            liveSurfaces = emptyMap(),
            event = AgentSseEvent.SurfaceStatus(10, "t1_research", "Timeline", "building", "正在整理时间轴…")
        )
        assertEquals("building", statuses["t1_research"]?.state)
    }
}
