package site.sangyong.zhixu.ui.paper

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.pdf.PdfBoxTextExtractor
import site.sangyong.zhixu.data.pdf.PdfWordBox

class ReadingContractTest {

    @Test
    fun quantizes_continuous_zoom_to_valid_backend_enum() {
        assertEquals("fit", ReadingContractUtils.quantizeZoom(1.0f, isFitWidth = true))
        assertEquals("0.75", ReadingContractUtils.quantizeZoom(0.72f, isFitWidth = false))
        assertEquals("1", ReadingContractUtils.quantizeZoom(1.12f, isFitWidth = false))
        assertEquals("1.5", ReadingContractUtils.quantizeZoom(1.48f, isFitWidth = false))
        assertEquals("2", ReadingContractUtils.quantizeZoom(1.92f, isFitWidth = false))
    }

    @Test
    fun validates_annotation_constraints_matching_papers_py() {
        assertEquals(
            "划词高亮需要填写简短批注内容",
            ReadingContractUtils.validateAnnotation(
                page = 3,
                totalPages = 18,
                text = "  ",
                quote = "hierarchical fusion",
                rects = listOf(listOf(0.1f, 0.2f, 0.5f, 0.03f)),
                rect = null,
                color = "yellow"
            )
        )
        assertEquals(
            null,
            ReadingContractUtils.validateAnnotation(
                page = 3,
                totalPages = 18,
                text = "关系门控关键设计",
                quote = "hierarchical fusion",
                rects = listOf(listOf(0.1f, 0.2f, 0.5f, 0.03f)),
                rect = null,
                color = "blue"
            )
        )
        // Box mark without text is valid in papers.py
        assertEquals(
            null,
            ReadingContractUtils.validateAnnotation(
                page = 3,
                totalPages = 18,
                text = "",
                quote = "",
                rects = emptyList(),
                rect = listOf(0.1f, 0.3f, 0.7f, 0.2f),
                color = "rose"
            )
        )
    }

    @Test
    fun merges_same_line_word_boxes_into_clean_rects() {
        val words = listOf(
            PdfWordBox("Relation", 0.10f, 0.20f, 0.22f, 0.22f),
            PdfWordBox("gating", 0.23f, 0.20f, 0.33f, 0.22f),
            PdfWordBox("weights", 0.10f, 0.24f, 0.20f, 0.26f)
        )
        val (quote, rects) = PdfBoxTextExtractor.buildSelectionPayload(words, 0, 2)
        assertEquals("Relation gating weights", quote)
        assertEquals(2, rects.size)
        assertTrue(rects[0][2] > 0.20f)
        assertFalse(rects[1].isEmpty())
    }

    @Test
    fun finds_word_at_point_with_exact_tolerance_and_margin_miss() {
        val words = listOf(
            PdfWordBox("Attention", 0.10f, 0.20f, 0.24f, 0.225f),
            PdfWordBox("is", 0.26f, 0.20f, 0.30f, 0.225f),
            PdfWordBox("all", 0.32f, 0.20f, 0.38f, 0.225f),
            PdfWordBox("you", 0.10f, 0.26f, 0.18f, 0.285f),
            PdfWordBox("need", 0.20f, 0.26f, 0.29f, 0.285f)
        )
        // Exact hit
        assertEquals(1, PdfBoxTextExtractor.findWordIndexAt(words, 0.28f, 0.21f))
        // Gap right next to word within tolerance
        assertEquals(2, PdfBoxTextExtractor.findWordIndexAt(words, 0.315f, 0.21f))
        // Far margin miss
        assertEquals(-1, PdfBoxTextExtractor.findWordIndexAt(words, 0.85f, 0.85f))
    }

    @Test
    fun handle_snap_prefers_same_line_across_horizontal_gaps() {
        val words = listOf(
            PdfWordBox("First", 0.10f, 0.20f, 0.20f, 0.225f),
            PdfWordBox("Line", 0.22f, 0.20f, 0.30f, 0.225f),
            PdfWordBox("Far", 0.65f, 0.20f, 0.72f, 0.225f),
            PdfWordBox("Second", 0.10f, 0.28f, 0.22f, 0.305f)
        )
        // Pointer at x=0.50 on first line (y=0.21): closer horizontally to "Far" on same line than "Second" below
        assertEquals(2, PdfBoxTextExtractor.findNearestWordForHandle(words, 0.50f, 0.21f))
        // Pointer dragged down onto second line y=0.295
        assertEquals(3, PdfBoxTextExtractor.findNearestWordForHandle(words, 0.15f, 0.295f))
    }
}
