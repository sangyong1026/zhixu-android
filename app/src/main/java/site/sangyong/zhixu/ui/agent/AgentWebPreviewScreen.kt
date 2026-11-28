package site.sangyong.zhixu.ui.agent

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.X
import kotlinx.coroutines.launch
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.speaker.SpeakerHtmlSanitizer
import java.io.File

/**
 * Seamless warm-paper WebView screen reserved specifically for interactive HTML deck previews
 * (both drafts and published materials) and HTML agent artifacts, with optional on-demand PDF export.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun AgentWebPreviewScreen(
    title: String,
    targetUrl: String,
    exportKind: String = "", // "draft" | "published" | ""
    exportTargetId: String = "",
    pdfExportable: Boolean = false,
    localHtmlPath: String = "",
    repo: ZhixuRepository,
    onOpenPdfFile: (title: String, file: File) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isPageLoading by remember { mutableStateOf(true) }
    var exportingPdf by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf("导出中") }
    var exportError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val canExportPdf = pdfExportable &&
        exportTargetId.isNotBlank() &&
        (exportKind == "draft" || exportKind == "published")

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ZhixuIconButton(
                icon = Lucide.ChevronLeft,
                contentDescription = "返回",
                onClick = onBack
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 6.dp)
            ) {
                Text(
                    text = title.ifBlank { "实时预览" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = when (exportKind) {
                        "draft" -> "演示草稿实时预览"
                        "published" -> "演示文稿实时预览"
                        "speaker_html" -> "讲稿文档预览"
                        else -> "HTML 成果预览"
                    },
                    style = MaterialTheme.typography.labelSmall
                )
            }

            if (canExportPdf) {
                ZhixuLightButton(
                    onClick = {
                        if (!exportingPdf) {
                            scope.launch {
                                exportingPdf = true
                                exportStatus = "导出中"
                                exportError = null
                                runCatching {
                                    repo.exportDeckToPdf(
                                        isDraft = exportKind == "draft",
                                        targetId = exportTargetId,
                                        onStatus = { msg -> exportStatus = if (msg.length > 8) "导出中" else msg }
                                    )
                                }.onSuccess { pdfFile ->
                                    exportingPdf = false
                                    onOpenPdfFile(title.ifBlank { "演示 PDF" }, pdfFile)
                                }.onFailure { err ->
                                    exportingPdf = false
                                    exportError = repo.network.formatThrowable(err)
                                }
                            }
                        }
                    },
                    enabled = !exportingPdf,
                    softBackground = true,
                    chromeHeight = 32.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    if (exportingPdf) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(13.dp),
                            strokeWidth = 1.8.dp,
                            color = ZhixuColors.CinnabarRed
                        )
                        Text(exportStatus, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Lucide.FileText, contentDescription = null, modifier = Modifier.size(13.dp))
                        Text("PDF 预览", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            } else if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                ZhixuIconButton(
                    icon = Lucide.ExternalLink,
                    contentDescription = "在浏览器打开",
                    onClick = {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(targetUrl)))
                        }
                    }
                )
            }
        }

        if (exportError != null) {
            Surface(
                color = ZhixuColors.RedWash,
                border = BorderStroke(1.dp, ZhixuColors.NoticeBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(15.dp))
                        Text(exportError!!, fontSize = 12.sp, color = ZhixuColors.CinnabarRed)
                    }
                    Icon(
                        Lucide.X,
                        contentDescription = "关闭错误",
                        tint = ZhixuColors.CinnabarRed,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable { exportError = null }
                    )
                }
            }
        }

        ZhixuHairline()

        val targetOrigin = remember(targetUrl) { originKey(targetUrl) }
        val isSpeakerDoc = exportKind == "speaker_html" && localHtmlPath.isNotBlank()
        val isDarkTheme = ZhixuColors.IsDark

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZhixuColors.PaperBg)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    val cm = CookieManager.getInstance()
                    cm.setAcceptCookie(true)
                    if (targetUrl.startsWith("http://") || targetUrl.startsWith("https://")) {
                        val originUrl = targetOrigin ?: targetUrl
                        repo.cookiesForUrl(targetUrl).forEach { cookie ->
                            val headerVal = buildString {
                                append(cookie.name).append('=').append(cookie.value)
                                append("; Path=").append(cookie.path)
                                if (cookie.secure) append("; Secure")
                                if (cookie.httpOnly) append("; HttpOnly")
                            }
                            cm.setCookie(originUrl, headerVal)
                        }
                        cm.flush()
                    }

                    WebView(ctx).apply {
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        cm.setAcceptThirdPartyCookies(this, true)
                        setBackgroundColor(
                            AndroidColor.parseColor(if (isSpeakerDoc && isDarkTheme) "#1E1C1A" else "#FAF8F4")
                        )
                        settings.javaScriptEnabled = !isSpeakerDoc
                        settings.domStorageEnabled = !isSpeakerDoc
                        settings.blockNetworkLoads = isSpeakerDoc
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, url: String?) {
                                isPageLoading = false
                            }

                            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                if (isSpeakerDoc) return true
                                val nextUrl = request?.url?.toString().orEmpty()
                                val nextOrigin = originKey(nextUrl)
                                val isSameOrigin = targetOrigin != null && nextOrigin == targetOrigin
                                return if (isSameOrigin || nextUrl == targetUrl || nextUrl.startsWith("https://zhixu.local/")) {
                                    false
                                } else if (nextUrl.startsWith("http://") || nextUrl.startsWith("https://")) {
                                    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(nextUrl))) }
                                    true
                                } else {
                                    true
                                }
                            }
                        }

                        if (localHtmlPath.isNotBlank()) {
                            val htmlFile = File(localHtmlPath)
                            val rawContent = runCatching { htmlFile.readText() }.getOrDefault("")
                            val finalHtml = if (isSpeakerDoc) {
                                SpeakerHtmlSanitizer.prepareDocumentHtml(rawContent, isDarkTheme)
                            } else {
                                rawContent
                            }
                            loadDataWithBaseURL("https://zhixu.local/", finalHtml, "text/html", "utf-8", null)
                        } else if (targetUrl.isNotBlank()) {
                            loadUrl(targetUrl)
                        }
                        webViewRef = this
                    }
                }
            )

            if (isPageLoading) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(ZhixuColors.PaperBg.copy(alpha = 0.88f)),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                }
            }
        }
    }
}

private fun originKey(rawUrl: String): String? {
    if (!rawUrl.startsWith("http://") && !rawUrl.startsWith("https://")) return null
    return runCatching {
        val u = Uri.parse(rawUrl)
        val scheme = u.scheme?.lowercase() ?: return null
        val host = u.host?.lowercase() ?: return null
        val port = u.port
        val defaultPort = if (scheme == "https") 443 else 80
        if (port == -1 || port == defaultPort) "$scheme://$host" else "$scheme://$host:$port"
    }.getOrNull()
}
