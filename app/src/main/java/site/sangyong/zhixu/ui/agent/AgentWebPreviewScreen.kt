package site.sangyong.zhixu.ui.agent

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.ExternalLink
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.speaker.SpeakerHtmlSanitizer
import java.io.File
import kotlin.math.roundToInt

/**
 * Seamless warm-paper WebView screen reserved specifically for interactive HTML deck previews
 * (both drafts and published materials) and HTML agent artifacts, with optional on-demand PDF export.
 */
@OptIn(ExperimentalMaterial3Api::class)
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
    val view = LocalView.current
    var isPageLoading by remember { mutableStateOf(true) }
    var loadProgress by remember { mutableIntStateOf(0) }
    val animatedProgress by animateFloatAsState(
        targetValue = (loadProgress.coerceIn(0, 100) / 100f),
        label = "webProgress"
    )
    var exportingPdf by remember { mutableStateOf(false) }
    var exportStatus by remember { mutableStateOf("导出中") }
    var exportError by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var customFullscreenView by remember { mutableStateOf<View?>(null) }
    var customViewCallback by remember { mutableStateOf<WebChromeClient.CustomViewCallback?>(null) }

    val isSpeakerDoc = exportKind == "speaker_html" && localHtmlPath.isNotBlank()
    val isPresentationDeck = exportKind == "draft" || exportKind == "published"
    val builtinFontSp by repo.prefs.builtinFontSpFlow.collectAsState(initial = 19f)
    val appSettings by repo.prefs.appSettingsFlow.collectAsState(initial = AppSettings())
    val textZoomPct = remember(builtinFontSp) {
        ((builtinFontSp / 18f) * 100f).roundToInt().coerceIn(75, 165)
    }

    fun exitCustomFullscreen() {
        val currentView = customFullscreenView
        (currentView?.parent as? ViewGroup)?.removeView(currentView)
        customFullscreenView = null
        val cb = customViewCallback
        customViewCallback = null
        cb?.onCustomViewHidden()
    }

    BackHandler(enabled = customFullscreenView != null) {
        exitCustomFullscreen()
    }

    DisposableEffect(view, customFullscreenView) {
        val window = context.findActivity()?.window
        val controller = if (window != null) WindowCompat.getInsetsController(window, view) else null
        if (customFullscreenView != null && controller != null) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(view, isSpeakerDoc, isPresentationDeck, customFullscreenView, appSettings.keepScreenOn) {
        val prev = view.keepScreenOn
        if ((isSpeakerDoc && appSettings.keepScreenOn) || isPresentationDeck || customFullscreenView != null) {
            view.keepScreenOn = true
        }
        onDispose { view.keepScreenOn = prev }
    }

    val canExportPdf = pdfExportable &&
        exportTargetId.isNotBlank() &&
        (exportKind == "draft" || exportKind == "published")

    DisposableEffect(Unit) {
        onDispose {
            val cb = customViewCallback
            customViewCallback = null
            customFullscreenView = null
            runCatching { cb?.onCustomViewHidden() }
            webViewRef?.apply {
                stopLoading()
                destroy()
            }
            webViewRef = null
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                .height(52.dp)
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
                    .padding(horizontal = 4.dp),
                horizontalAlignment = if (isSpeakerDoc) Alignment.CenterHorizontally else Alignment.Start,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title.ifBlank { "实时预览" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = if (isSpeakerDoc) TextAlign.Center else TextAlign.Start
                )
                Text(
                    text = when (exportKind) {
                        "draft" -> "演示草稿实时预览"
                        "published" -> "演示文稿实时预览"
                        "speaker_html" -> "讲稿文档预览"
                        else -> "HTML 成果预览"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    textAlign = if (isSpeakerDoc) TextAlign.Center else TextAlign.Start
                )
            }

            if (isSpeakerDoc) {
                ZhixuIconButton(
                    icon = Lucide.SlidersHorizontal,
                    contentDescription = "阅读设置",
                    onClick = { showSettingsSheet = true }
                )
            } else if (canExportPdf) {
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
                    contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.padding(end = 8.dp)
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
        val isDarkTheme = ZhixuColors.IsDark

        val preparedLocalHtml by produceState<String?>(
            initialValue = if (localHtmlPath.isBlank()) "" else null,
            localHtmlPath,
            isSpeakerDoc,
            isDarkTheme
        ) {
            value = if (localHtmlPath.isBlank()) {
                ""
            } else {
                withContext(Dispatchers.IO) {
                    val rawContent = runCatching { File(localHtmlPath).readText(Charsets.UTF_8) }.getOrDefault("")
                    if (isSpeakerDoc) {
                        SpeakerHtmlSanitizer.prepareDocumentHtml(rawContent, isDarkTheme)
                    } else {
                        rawContent
                    }
                }
            }
        }

        LaunchedEffect(webViewRef, isSpeakerDoc, textZoomPct) {
            val wv = webViewRef ?: return@LaunchedEffect
            if (isSpeakerDoc && wv.settings.textZoom != textZoomPct) {
                wv.settings.textZoom = textZoomPct
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(ZhixuColors.PaperBg)
        ) {
            val readyHtml = preparedLocalHtml
            if (readyHtml != null) {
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
                        settings.mediaPlaybackRequiresUserGesture = false
                        settings.loadWithOverviewMode = true
                        settings.useWideViewPort = true
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        if (isSpeakerDoc) {
                            settings.textZoom = textZoomPct
                        }
                        webChromeClient = object : WebChromeClient() {
                            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                loadProgress = newProgress
                                if (newProgress >= 100) isPageLoading = false
                            }

                            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                                if (view == null) {
                                    callback?.onCustomViewHidden()
                                    return
                                }
                                if (customFullscreenView != null) {
                                    customViewCallback?.onCustomViewHidden()
                                }
                                (view.parent as? ViewGroup)?.removeView(view)
                                customFullscreenView = view
                                customViewCallback = callback
                            }

                            override fun onHideCustomView() {
                                exitCustomFullscreen()
                            }
                        }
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
                            loadDataWithBaseURL("https://zhixu.local/", readyHtml, "text/html", "utf-8", null)
                        } else if (targetUrl.isNotBlank()) {
                            loadUrl(targetUrl)
                        }
                        webViewRef = this
                    }
                },
                update = { wv ->
                    if (isSpeakerDoc && wv.settings.textZoom != textZoomPct) {
                        wv.settings.textZoom = textZoomPct
                    }
                }
            )
            }

            androidx.compose.animation.AnimatedVisibility(
                visible = isPageLoading && loadProgress < 100,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
            ) {
                LinearProgressIndicator(
                    progress = { animatedProgress.coerceAtLeast(0.05f) },
                    color = ZhixuColors.CinnabarRed,
                    trackColor = Color.Transparent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(2.5.dp)
                )
            }
        }
    }

    if (isSpeakerDoc && showSettingsSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showSettingsSheet = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("阅读设置", style = MaterialTheme.typography.titleMedium)

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ZhixuColors.PanelBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("文档讲稿正文字号", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = "${builtinFontSp.roundToInt()}sp",
                                color = ZhixuColors.CinnabarRed,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ZhixuLightButton(
                                onClick = {
                                    scope.launch { repo.prefs.setBuiltinFontSp((builtinFontSp - 1f).coerceIn(15f, 26f)) }
                                }
                            ) {
                                Text("A− 缩小", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            ZhixuLightButton(
                                onClick = {
                                    scope.launch { repo.prefs.setBuiltinFontSp((builtinFontSp + 1f).coerceIn(15f, 26f)) }
                                }
                            ) {
                                Text("A+ 放大", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            }
                            ZhixuLightButton(
                                onClick = {
                                    webViewRef?.scrollTo(0, 0)
                                    showSettingsSheet = false
                                }
                            ) {
                                Text("回到顶部", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }

    customFullscreenView?.let { fsView ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    FrameLayout(ctx)
                },
                update = { container ->
                    if (container.childCount != 1 || container.getChildAt(0) !== fsView) {
                        container.removeAllViews()
                        (fsView.parent as? ViewGroup)?.removeView(fsView)
                        container.addView(
                            fsView,
                            FrameLayout.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                        )
                    }
                }
            )
        }
    }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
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
