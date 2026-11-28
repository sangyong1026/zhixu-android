package site.sangyong.zhixu.data.prefs

import kotlin.math.roundToInt

enum class PdfPagingMode(
    val key: String,
    val label: String,
    val description: String
) {
    HORIZONTAL(
        key = "horizontal",
        label = "左右翻页",
        description = "左右滑动整页切换，适合逐页精读与演示预览"
    ),
    VERTICAL_CONTINUOUS(
        key = "vertical",
        label = "上下连贯翻页",
        description = "纵向多页连续滚动，适合通读长论文"
    );

    companion object {
        fun fromKey(key: String?): PdfPagingMode =
            entries.firstOrNull { it.key == key } ?: HORIZONTAL
    }
}

enum class PdfRenderQuality(
    val key: String,
    val label: String,
    val baseScale: Float,
    val zoomedScale: Float,
    val maxWidthPx: Int
) {
    STANDARD(
        key = "standard",
        label = "标准（更省内存）",
        baseScale = 1.2f,
        zoomedScale = 1.8f,
        maxWidthPx = 1800
    ),
    HIGH(
        key = "high",
        label = "高清（文字更锐利）",
        baseScale = 1.5f,
        zoomedScale = 2.2f,
        maxWidthPx = 2400
    );

    fun computeRenderWidth(viewportWidthPx: Int, isZoomed: Boolean): Int {
        val scale = if (isZoomed) zoomedScale else baseScale
        return (viewportWidthPx.coerceAtLeast(360) * scale)
            .roundToInt()
            .coerceIn(360, maxWidthPx)
    }

    companion object {
        fun fromKey(key: String?): PdfRenderQuality =
            entries.firstOrNull { it.key == key } ?: HIGH
    }
}

enum class DeckPreviewMode(
    val key: String,
    val label: String,
    val description: String
) {
    INSTANT_WEB(
        key = "instant_web",
        label = "实时交互预览",
        description = "点击演示卡片直接秒开交互幻灯片，顶栏仍可按需切换 PDF 预览"
    ),
    NATIVE_PDF(
        key = "native_pdf",
        label = "原生 PDF 预览",
        description = "点击演示卡片自动导出并打开原生 PDF，支持离线与自由缩放"
    );

    companion object {
        fun fromKey(key: String?): DeckPreviewMode =
            entries.firstOrNull { it.key == key } ?: INSTANT_WEB
    }
}

enum class AppThemeMode(
    val key: String,
    val label: String
) {
    SYSTEM(
        key = "system",
        label = "跟随系统"
    ),
    LIGHT(
        key = "light",
        label = "浅色"
    ),
    DARK(
        key = "dark",
        label = "深色"
    );

    companion object {
        fun fromKey(key: String?): AppThemeMode =
            entries.firstOrNull { it.key == key } ?: SYSTEM
    }
}

enum class PdfColorFilterMode(
    val key: String,
    val label: String,
    val description: String
) {
    ORIGINAL(
        key = "original",
        label = "原色",
        description = "保持原始白纸与彩图色彩"
    ),
    SEPIA(
        key = "sepia",
        label = "暖黄",
        description = "柔和暖宣纸色调，长时间阅读更舒适"
    ),
    NIGHT(
        key = "night",
        label = "夜间",
        description = "暖墨深色反色，适合暗光环境看论文"
    ),
    FOLLOW_THEME(
        key = "follow_theme",
        label = "随主题",
        description = "浅色主题保持原色，深色主题自动切换夜间护眼"
    );

    companion object {
        fun fromKey(key: String?): PdfColorFilterMode =
            entries.firstOrNull { it.key == key } ?: ORIGINAL
    }
}

data class AppSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val pdfColorFilterMode: PdfColorFilterMode = PdfColorFilterMode.ORIGINAL,
    val pdfPagingMode: PdfPagingMode = PdfPagingMode.HORIZONTAL,
    val pdfRenderQuality: PdfRenderQuality = PdfRenderQuality.HIGH,
    val defaultHighlightColor: String = "yellow",
    val deckPreviewMode: DeckPreviewMode = DeckPreviewMode.INSTANT_WEB,
    val keepScreenOn: Boolean = true,
    val speakerAutoCollapse: Boolean = true,
    val builtinFontSp: Float = 19f,
    val defaultCacheOfflineOnImport: Boolean = true,
    val notifyAgentResult: Boolean = true,
    val notifySpeakerLive: Boolean = true
)

fun normalizeHighlightColor(raw: String?): String = when (raw) {
    "yellow", "blue", "rose" -> raw
    else -> "yellow"
}
