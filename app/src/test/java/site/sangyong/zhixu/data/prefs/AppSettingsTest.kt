package site.sangyong.zhixu.data.prefs

import org.junit.Assert.assertEquals
import org.junit.Test

class AppSettingsTest {

    @Test
    fun `pdf paging mode maps stored keys and falls back to horizontal`() {
        assertEquals(PdfPagingMode.HORIZONTAL, PdfPagingMode.fromKey("horizontal"))
        assertEquals(PdfPagingMode.VERTICAL_CONTINUOUS, PdfPagingMode.fromKey("vertical"))
        assertEquals(PdfPagingMode.HORIZONTAL, PdfPagingMode.fromKey(null))
        assertEquals(PdfPagingMode.HORIZONTAL, PdfPagingMode.fromKey("unknown_mode"))
    }

    @Test
    fun `pdf render quality computes clamped widths for normal and zoomed states`() {
        assertEquals(PdfRenderQuality.HIGH, PdfRenderQuality.fromKey(null))
        assertEquals(PdfRenderQuality.STANDARD, PdfRenderQuality.fromKey("standard"))

        assertEquals(1296, PdfRenderQuality.STANDARD.computeRenderWidth(1080, isZoomed = false))
        assertEquals(1800, PdfRenderQuality.STANDARD.computeRenderWidth(1200, isZoomed = true))

        assertEquals(1620, PdfRenderQuality.HIGH.computeRenderWidth(1080, isZoomed = false))
        assertEquals(2400, PdfRenderQuality.HIGH.computeRenderWidth(1400, isZoomed = true))
        assertEquals(432, PdfRenderQuality.STANDARD.computeRenderWidth(100, isZoomed = false))
    }

    @Test
    fun `highlight color normalizer preserves valid colors and defaults invalid values`() {
        assertEquals("yellow", normalizeHighlightColor("yellow"))
        assertEquals("blue", normalizeHighlightColor("blue"))
        assertEquals("rose", normalizeHighlightColor("rose"))
        assertEquals("yellow", normalizeHighlightColor("green"))
        assertEquals("yellow", normalizeHighlightColor(null))
    }

    @Test
    fun `deck preview mode maps stored keys and defaults to instant web`() {
        assertEquals(DeckPreviewMode.INSTANT_WEB, DeckPreviewMode.fromKey("instant_web"))
        assertEquals(DeckPreviewMode.NATIVE_PDF, DeckPreviewMode.fromKey("native_pdf"))
        assertEquals(DeckPreviewMode.INSTANT_WEB, DeckPreviewMode.fromKey(null))
        assertEquals(DeckPreviewMode.INSTANT_WEB, DeckPreviewMode.fromKey("unknown"))
        assertEquals(DeckPreviewMode.INSTANT_WEB, AppSettings().deckPreviewMode)
    }
}
