package site.sangyong.zhixu.ui.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPageRangeParserTest {

    @Test
    fun `blank input returns empty list representing full paper`() {
        val res = AgentPageRangeParser.parse("   ", maxPage = 20)
        assertTrue(res.isSuccess)
        assertEquals(emptyList<Int>(), res.getOrThrow())
    }

    @Test
    fun `parses mixed single pages and ranges sorted without duplicates`() {
        val res = AgentPageRangeParser.parse("5, 1-3，2、8-9", maxPage = 20)
        assertTrue(res.isSuccess)
        assertEquals(listOf(1, 2, 3, 5, 8, 9), res.getOrThrow())
        assertEquals("1-3, 5, 8-9", AgentPageRangeParser.format(res.getOrThrow()))
    }

    @Test
    fun `rejects out of bounds or inverted ranges`() {
        assertTrue(AgentPageRangeParser.parse("0-3", maxPage = 10).isFailure)
        assertTrue(AgentPageRangeParser.parse("5-3", maxPage = 10).isFailure)
        assertTrue(AgentPageRangeParser.parse("12", maxPage = 10).isFailure)
        assertTrue(AgentPageRangeParser.parse("abc", maxPage = 10).isFailure)
    }
}
