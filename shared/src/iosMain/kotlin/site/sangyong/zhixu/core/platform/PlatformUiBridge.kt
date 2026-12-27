@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package site.sangyong.zhixu.core.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.X
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.dataWithBytes
import platform.Foundation.writeToFile
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.popoverPresentationController
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton

@Composable
actual fun rememberPlatformUrlOpener(): (String) -> Unit = remember {
    { url ->
        NSURL.URLWithString(url)?.let { nsUrl ->
            UIApplication.sharedApplication.openURL(nsUrl, emptyMap<Any?, Any>(), null)
        }
    }
}

actual fun getCachedPlatformLatexImage(
    latex: String,
    textSizePx: Float,
    colorArgb: Int
): ImageBitmap? = null

actual fun renderPlatformLatexImage(
    latex: String,
    textSizePx: Float,
    colorArgb: Int
): ImageBitmap? = null

private fun findTopViewController(): UIViewController? {
    val scenes = UIApplication.sharedApplication.connectedScenes
    var root: UIViewController? = null
    for (scene in scenes) {
        val windowScene = scene as? UIWindowScene ?: continue
        val windows = windowScene.windows
        for (w in windows) {
            val win = w as? UIWindow ?: continue
            if (win.isKeyWindow() && win.rootViewController != null) {
                root = win.rootViewController
                break
            }
        }
        if (root != null) break
    }
    var current = root
    while (current?.presentedViewController != null) {
        current = current.presentedViewController
    }
    return current
}

@Composable
actual fun rememberVisualPngSharer(): suspend (
    title: String,
    subtitle: String?,
    image: ImageBitmap,
    density: Float,
    isDark: Boolean
) -> Unit = remember {
    { title, _, image, _, _ ->
        runCatching {
            val pngBytes = withContext(Dispatchers.Default) {
                val skiaBitmap = image.asSkiaBitmap()
                val skiaImage = Image.makeFromBitmap(skiaBitmap)
                skiaImage.encodeToData(EncodedImageFormat.PNG)?.bytes
            } ?: return@runCatching

            val safeTitle = title
                .replace(Regex("[/\\\\:*?\"<>|\\s]+"), "_")
                .trim('_')
                .take(40)
                .ifBlank { "zhixu_visual" }
            val tempDir = NSTemporaryDirectory().trimEnd('/')
            val filePath = "$tempDir/${safeTitle}.png"
            val nsData = pngBytes.usePinned { pinned ->
                NSData.dataWithBytes(pinned.addressOf(0), pngBytes.size.toULong())
            }
            nsData.writeToFile(filePath, atomically = true)

            withContext(Dispatchers.Main) {
                val topVc = findTopViewController() ?: return@withContext
                val fileUrl = NSURL.fileURLWithPath(filePath)
                val activity = UIActivityViewController(
                    activityItems = listOf(fileUrl),
                    applicationActivities = null
                )
                activity.popoverPresentationController?.sourceView = topVc.view
                topVc.presentViewController(activity, animated = true, completion = null)
            }
        }
    }
}

@Composable
actual fun VisualCardFullscreenDialog(
    title: String,
    subtitle: String?,
    isExporting: Boolean,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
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
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ZhixuIconButton(
                    icon = Lucide.X,
                    contentDescription = "关闭全屏",
                    onClick = onDismiss
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle?.takeIf { it.isNotBlank() } ?: "全屏查看",
                        fontSize = 11.5.sp,
                        color = ZhixuColors.InkMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                ZhixuLightButton(
                    onClick = onSharePng,
                    enabled = !isExporting,
                    chromeHeight = 34.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Icon(Lucide.Share2, contentDescription = null, modifier = Modifier.size(13.dp))
                    Text(if (isExporting) "导出中…" else "分享 PNG", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            ZhixuHairline()
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .background(ZhixuColors.CanvasBg)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    content()
                }
            }
        }
    }
}
