package site.sangyong.zhixu.ui.speaker

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpeakerHtmlSanitizerTest {

    @Test
    fun `strips active scripts, event handlers, and javascript urls while keeping anchors and content`() {
        val raw = """
            <!doctype html>
            <html>
            <head><meta http-equiv="refresh" content="0;url=https://evil.example"></head>
            <body>
                <script>alert('xss')</script>
                <iframe src="https://evil.example"></iframe>
                <h2 id="section-1" onclick="steal()">开场说明</h2>
                <p>第一段正文 <a href="javascript:alert(1)">点击</a></p>
                <img src="data:image/png;base64,AAA" onerror="boom()">
            </body>
            </html>
        """.trimIndent()

        val prepared = SpeakerHtmlSanitizer.prepareDocumentHtml(raw, isDark = false)
        assertFalse(prepared.contains("<script", ignoreCase = true))
        assertFalse(prepared.contains("<iframe", ignoreCase = true))
        assertFalse(prepared.contains("http-equiv=\"refresh\"", ignoreCase = true))
        assertFalse(prepared.contains("onclick=", ignoreCase = true))
        assertFalse(prepared.contains("onerror=", ignoreCase = true))
        assertFalse(prepared.contains("javascript:", ignoreCase = true))
        assertTrue(prepared.contains("id=\"section-1\""))
        assertTrue(prepared.contains("开场说明"))
        assertTrue(prepared.contains("zhixu-speaker-style"))
        assertTrue(prepared.contains("#FAF8F4"))
    }

    @Test
    fun `applies dark mode palette and wraps plain fragments cleanly`() {
        val fragment = "<h1 id=\"sec-a\">方法细节</h1><p>公式推导如下</p>"
        val prepared = SpeakerHtmlSanitizer.prepareDocumentHtml(fragment, isDark = true)
        assertTrue(prepared.contains("#1E1C1A"))
        assertTrue(prepared.contains("#EDE9E2"))
        assertTrue(prepared.contains("name=\"viewport\""))
        assertTrue(prepared.contains("id=\"sec-a\""))

        val js = SpeakerHtmlSanitizer.buildAnchorScrollJs("sec-\"a\"\\1")
        assertTrue(js.contains("getElementById"))
        assertTrue(js.contains("scrollIntoView"))
    }
}
