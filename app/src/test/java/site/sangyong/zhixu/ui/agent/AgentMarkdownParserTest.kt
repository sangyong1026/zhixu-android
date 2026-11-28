package site.sangyong.zhixu.ui.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentMarkdownParserTest {

    @Test
    fun `parses headings, lists, code blocks, tables, and block math`() {
        val md = """
            ## 实验结果总结

            我们得到公式如下：

            $$
            E = mc^2
            $$

            - **样本量**：`N = 120`
            - 参见 [论文主页](https://example.com)

            | 方法 | 准确率 |
            | --- | --- |
            | 基线 | 81.2% |
            | 本文方法 | 92.5% |

            ```python
            print("ok")
            ```
        """.trimIndent()

        val blocks = AgentMarkdownParser.parse(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(2, (blocks[0] as MarkdownBlock.Heading).level)
        assertTrue(blocks.any { it is MarkdownBlock.MathBlock && it.latex == "E = mc^2" })
        assertTrue(blocks.any { it is MarkdownBlock.BulletList && it.items.size == 2 })
        val table = blocks.first { it is MarkdownBlock.TableBlock } as MarkdownBlock.TableBlock
        assertEquals(2, table.headers.size)
        assertEquals(2, table.rows.size)
        val code = blocks.first { it is MarkdownBlock.CodeBlock } as MarkdownBlock.CodeBlock
        assertEquals("python", code.language)
        assertEquals("""print("ok")""", code.code)
    }

    @Test
    fun `parses inline math and keeps incomplete streaming math safe`() {
        val complete = AgentMarkdownParser.parseInlines("损失函数为 ${'$'}\\mathcal{L}_{total}$ 和 ${'$'}x_i$")
        assertEquals(2, complete.count { it is MarkdownInline.Math })

        val incomplete = AgentMarkdownParser.parseInlines("设总能量为 ${'$'}E = mc^2")
        assertTrue(incomplete.none { it is MarkdownInline.Math })
        assertTrue(incomplete.any { it is MarkdownInline.Text && it.value.contains("${'$'}E = mc^2") })

        val currency = AgentMarkdownParser.parseInlines("费用约 ${'$'}100 到 ${'$'}200 美元")
        assertTrue(currency.none { it is MarkdownInline.Math })
    }

    @Test
    fun `table columns fill container width when narrow and detect agent file paths`() {
        val widths = computeTableColumnWidthsDp(
            headers = listOf(
                listOf(MarkdownInline.Text("group")),
                listOf(MarkdownInline.Text("score 均值")),
                listOf(MarkdownInline.Text("latency_ms 均值"))
            ),
            rows = listOf(
                listOf(listOf(MarkdownInline.Text("Control")), listOf(MarkdownInline.Text("75.0")), listOf(MarkdownInline.Text("130.0"))),
                listOf(listOf(MarkdownInline.Text("Treatment")), listOf(MarkdownInline.Text("95.0")), listOf(MarkdownInline.Text("100.0")))
            ),
            colCount = 3,
            availableWidthDp = 360f
        )
        assertEquals(3, widths.size)
        assertEquals(360f, widths.sum(), 0.01f)
        assertTrue(widths[2] > widths[0])

        val wideWidths = computeTableColumnWidthsDp(
            headers = (1..5).map { listOf(MarkdownInline.Text("Column Header $it Long")) },
            rows = emptyList(),
            colCount = 5,
            availableWidthDp = 360f
        )
        assertTrue(wideWidths.sum() > 360f)

        assertTrue(isAgentFileApiPath("/api/agent/files/a9c65d2639764fbb8c4c87c268f266a9"))
        assertEquals(
            "a9c65d2639764fbb8c4c87c268f266a9",
            extractAgentFileId(" /api/agent/files/a9c65d2639764fbb8c4c87c268f266a9 ")
        )
        assertTrue(!isAgentFileApiPath("group_mean_result.csv"))
        assertTrue(!isAgentFileApiPath("https://example.com/file.csv"))
    }
}
