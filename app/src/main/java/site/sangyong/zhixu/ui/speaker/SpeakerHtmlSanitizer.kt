package site.sangyong.zhixu.ui.speaker

/**
 * Sanitizes attached HTML/document speaker scripts for offline WebView rendering,
 * applies warm-paper light/dark styling and anchor jump helpers.
 */
object SpeakerHtmlSanitizer {

    private val scriptBlockRegex = Regex("(?is)<script\\b[^>]*>.*?</script\\s*>")
    private val scriptSelfClosingRegex = Regex("(?is)<script\\b[^>]*/>")
    private val iframeBlockRegex = Regex("(?is)<iframe\\b[^>]*>.*?</iframe\\s*>|<iframe\\b[^>]*/>")
    private val objectBlockRegex = Regex("(?is)<object\\b[^>]*>.*?</object\\s*>")
    private val embedTagRegex = Regex("(?is)<embed\\b[^>]*>")
    private val metaRefreshRegex = Regex("(?is)<meta\\b[^>]*http-equiv\\s*=\\s*[\"']?refresh[\"']?[^>]*>")
    private val inlineEventAttrRegex = Regex("(?is)\\s+on[a-z0-9_]+\\s*=\\s*(?:\"[^\"]*\"|'[^']*'|[^\\s>]+)")
    private val dangerousUrlAttrRegex = Regex(
        "(?is)\\b(href|src|action|formaction)\\s*=\\s*([\"'])\\s*(?:javascript|vbscript|data:text/html):[^\"']*\\2"
    )
    private val viewportMetaRegex = Regex("(?is)<meta\\b[^>]*name\\s*=\\s*[\"']?viewport[\"']?[^>]*>")
    private val headCloseRegex = Regex("(?is)</head\\s*>")
    private val htmlOpenRegex = Regex("(?is)<html\\b[^>]*>")
    private val bodyOpenRegex = Regex("(?is)<body\\b[^>]*>")

    fun sanitizeHtml(rawHtml: String): String {
        var cleaned = rawHtml
            .replace("\uFEFF", "")
            .replace(scriptBlockRegex, "")
            .replace(scriptSelfClosingRegex, "")
            .replace(iframeBlockRegex, "")
            .replace(objectBlockRegex, "")
            .replace(embedTagRegex, "")
            .replace(metaRefreshRegex, "")
            .replace(inlineEventAttrRegex, "")
            .replace(dangerousUrlAttrRegex) { m -> "${m.groupValues[1]}=${m.groupValues[2]}#${m.groupValues[2]}" }
        return cleaned
    }

    fun prepareDocumentHtml(rawHtml: String, isDark: Boolean): String {
        val sanitized = sanitizeHtml(rawHtml)
        val hasViewport = viewportMetaRegex.containsMatchIn(sanitized)
        val bg = if (isDark) "#1E1C1A" else "#FAF8F4"
        val panelBg = if (isDark) "#23201D" else "#F2EFE9"
        val ink = if (isDark) "#EDE9E2" else "#1C1917"
        val muted = if (isDark) "#A8A198" else "#78716C"
        val hairline = if (isDark) "rgba(245,239,230,0.14)" else "rgba(28,25,23,0.12)"
        val highlightBg = if (isDark) "rgba(217,83,65,0.22)" else "rgba(166,50,34,0.12)"
        val accent = if (isDark) "#D95341" else "#A63222"

        val headExtras = buildString {
            if (!hasViewport) {
                append("""<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=3">""")
            }
            append(
                """<style id="zhixu-speaker-style">
html,body{box-sizing:border-box;background:$bg!important;color:$ink!important;margin:0 auto;padding:18px 18px 42vh!important;max-width:46rem;line-height:1.72;overflow-wrap:anywhere;-webkit-text-size-adjust:100%}
body *{max-width:100%!important;box-sizing:border-box}
p,li,dd,dt,blockquote,td,th{color:inherit!important}
h1,h2,h3,h4,h5,h6{color:$ink!important;line-height:1.4;scroll-margin-top:16px}
a{color:$accent!important}
img,svg,video,canvas{height:auto!important;max-width:100%!important}
pre,code{background:$panelBg!important;color:$ink!important;border-radius:6px;white-space:pre-wrap;word-break:break-word}
table{display:block;overflow-x:auto;border-collapse:collapse}
td,th{border:1px solid $hairline!important;padding:6px 8px}
hr{border:none;border-top:1px solid $hairline}
[id]{scroll-margin-top:16px}
.zhixu-anchor-flash{background:$highlightBg!important;border-radius:6px;transition:background-color .45s ease}
::selection{background:$highlightBg}
@media (prefers-color-scheme:dark){body{color-scheme:${if (isDark) "dark" else "light"}}}
</style>"""
            )
            if (muted.isNotEmpty()) {
                append("")
            }
        }

        val headMatch = headCloseRegex.find(sanitized)
        if (headMatch != null) {
            return sanitized.replaceRange(headMatch.range, "$headExtras${headMatch.value}")
        }
        val bodyMatch = bodyOpenRegex.find(sanitized)
        if (bodyMatch != null) {
            return sanitized.replaceRange(bodyMatch.range, "<head>$headExtras</head>${bodyMatch.value}")
        }
        val htmlMatch = htmlOpenRegex.find(sanitized)
        if (htmlMatch != null) {
            return sanitized.replaceRange(htmlMatch.range, "${htmlMatch.value}<head>$headExtras</head>")
        }
        return """<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">$headExtras</head><body>$sanitized</body></html>"""
    }

    fun buildAnchorScrollJs(anchorId: String): String {
        val escaped = escapeJsString(anchorId)
        return """
            (function(){
              var id = $escaped;
              if(!id) return false;
              var el = document.getElementById(id) || (document.getElementsByName ? document.getElementsByName(id)[0] : null);
              if(!el) return false;
              try { el.scrollIntoView({behavior:'smooth', block:'start'}); }
              catch(e){ el.scrollIntoView(true); }
              try {
                el.classList.add('zhixu-anchor-flash');
                setTimeout(function(){ el.classList.remove('zhixu-anchor-flash'); }, 1100);
              } catch(e){}
              return true;
            })();
        """.trimIndent()
    }

    fun buildScrollTopJs(): String =
        "(function(){try{window.scrollTo({top:0,behavior:'smooth'});}catch(e){window.scrollTo(0,0);}})();"

    private fun escapeJsString(raw: String): String = buildString(raw.length + 2) {
        append('"')
        for (ch in raw) {
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                '<' -> append("\\u003C")
                '>' -> append("\\u003E")
                else -> append(ch)
            }
        }
        append('"')
    }
}
