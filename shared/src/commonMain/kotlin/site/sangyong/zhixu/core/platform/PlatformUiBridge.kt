package site.sangyong.zhixu.core.platform

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Platform external URL opener (ACTION_VIEW on Android, UIApplication on iOS, Desktop.browse on JVM).
 */
@Composable
expect fun rememberPlatformUrlOpener(): (String) -> Unit

/**
 * Non-blocking cache lookup for an already rasterized LaTeX formula bitmap.
 */
expect fun getCachedPlatformLatexImage(
    latex: String,
    textSizePx: Float,
    colorArgb: Int
): ImageBitmap?

/**
 * Platform LaTeX formula renderer returning a rasterized ImageBitmap when supported (JLatexMath on Android),
 * or null to trigger clean monospace formula fallback.
 */
expect fun renderPlatformLatexImage(
    latex: String,
    textSizePx: Float,
    colorArgb: Int
): ImageBitmap?

/**
 * Platform high-DPI visual card PNG exporter + share sheet trigger.
 */
@Composable
expect fun rememberVisualPngSharer(): suspend (
    title: String,
    subtitle: String?,
    image: ImageBitmap,
    density: Float,
    isDark: Boolean
) -> Unit

/**
 * Fullscreen interactive viewer dialog for A2UI visual cards (charts, flowcharts, data tables).
 */
@Composable
expect fun VisualCardFullscreenDialog(
    title: String,
    subtitle: String?,
    isExporting: Boolean,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
)
