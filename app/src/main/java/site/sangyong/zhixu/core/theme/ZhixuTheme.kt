package site.sangyong.zhixu.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import site.sangyong.zhixu.R

/**
 * Bundled bilingual editorial serif (Noto Serif SC Medium/Bold) matching Zhixu web.
 */
val ZhixuSerif = FontFamily(
    Font(R.font.zhixu_serif_medium, FontWeight.Normal),
    Font(R.font.zhixu_serif_medium, FontWeight.Medium),
    Font(R.font.zhixu_serif_medium, FontWeight.SemiBold),
    Font(R.font.zhixu_serif_bold, FontWeight.Bold)
)

@Immutable
data class ZhixuPalette(
    val isDark: Boolean,
    val paperBg: Color,
    val panelBg: Color,
    val canvasBg: Color,
    val sheetWhite: Color,
    val inkPrimary: Color,
    val inkMuted: Color,
    val inkSubtle: Color,
    val hairline: Color,
    val buttonBorder: Color,
    val shadowAmbient: Color,
    val shadowSpot: Color,
    val cinnabarRed: Color,
    val redWash: Color,
    val redWashBorder: Color,
    val noticeBorder: Color,
    val liveGreen: Color,
    val liveGreenWash: Color,
    val liveGreenBorder: Color,
    val pausedAmber: Color,
    val pausedAmberWash: Color,
    val pausedAmberBorder: Color,
    val highlightYellow: Color,
    val highlightYellowBorder: Color,
    val highlightBlue: Color,
    val highlightBlueBorder: Color,
    val highlightRose: Color,
    val highlightRoseBorder: Color,
    val brandInk: Color,
    val brandCinnabar: Color,
    val chartStone: Color,
    val chartGridLine: Color,
    val chartBaseline: Color
)

val LightZhixuPalette = ZhixuPalette(
    isDark = false,
    paperBg = Color(0xFFFAF8F4),
    panelBg = Color(0xFFF2EFE9),
    canvasBg = Color(0xFFEBE6DD),
    sheetWhite = Color(0xFFFFFFFF),
    inkPrimary = Color(0xFF1C1917),
    inkMuted = Color(0xFF78716C),
    inkSubtle = Color(0xFFA8A29E),
    hairline = Color(0x141C1917),
    buttonBorder = Color(0x241C1917),
    shadowAmbient = Color(0x141C1917),
    shadowSpot = Color(0x1F1C1917),
    cinnabarRed = Color(0xFFA63222),
    redWash = Color(0xFFF9ECE9),
    redWashBorder = Color(0xFFE9C7C0),
    noticeBorder = Color(0xFFEDD7CC),
    liveGreen = Color(0xFF2E6F4E),
    liveGreenWash = Color(0xFFEAF3EE),
    liveGreenBorder = Color(0xFFC2DACB),
    pausedAmber = Color(0xFF8D4A10),
    pausedAmberWash = Color(0xFFFBF1E6),
    pausedAmberBorder = Color(0xFFEAD9C5),
    highlightYellow = Color(0x80F6DC73),
    highlightYellowBorder = Color(0xFFC6A227),
    highlightBlue = Color(0x7AA8CCF5),
    highlightBlueBorder = Color(0xFF4A83C0),
    highlightRose = Color(0x85F2B4BC),
    highlightRoseBorder = Color(0xFFC05A68),
    brandInk = Color(0xFF181818),
    brandCinnabar = Color(0xFFD93845),
    chartStone = Color(0xFFCBC6BC),
    chartGridLine = Color(0xFFEAE5DC),
    chartBaseline = Color(0xFFD5D0C6)
)

val DarkZhixuPalette = ZhixuPalette(
    isDark = true,
    paperBg = Color(0xFF141312),
    panelBg = Color(0xFF23201D),
    canvasBg = Color(0xFF0E0D0C),
    sheetWhite = Color(0xFF1E1C1A),
    inkPrimary = Color(0xFFEDE9E2),
    inkMuted = Color(0xFFA8A198),
    inkSubtle = Color(0xFF736D66),
    hairline = Color(0x1FF5EFE6),
    buttonBorder = Color(0x2EF5EFE6),
    shadowAmbient = Color(0x40000000),
    shadowSpot = Color(0x59000000),
    cinnabarRed = Color(0xFFD95341),
    redWash = Color(0xFF2F1D1B),
    redWashBorder = Color(0xFF63322B),
    noticeBorder = Color(0xFF5A332A),
    liveGreen = Color(0xFF4CAF7D),
    liveGreenWash = Color(0xFF172920),
    liveGreenBorder = Color(0xFF2A523E),
    pausedAmber = Color(0xFFE09F52),
    pausedAmberWash = Color(0xFF2B2116),
    pausedAmberBorder = Color(0xFF5B4124),
    highlightYellow = Color(0x80F6DC73),
    highlightYellowBorder = Color(0xFFE0BA3E),
    highlightBlue = Color(0x7AA8CCF5),
    highlightBlueBorder = Color(0xFF6BA3DE),
    highlightRose = Color(0x85F2B4BC),
    highlightRoseBorder = Color(0xFFD97280),
    brandInk = Color(0xFFFFFDF8),
    brandCinnabar = Color(0xFFD93845),
    chartStone = Color(0xFF6E6860),
    chartGridLine = Color(0xFF2E2A26),
    chartBaseline = Color(0xFF4B4640)
)

val LocalZhixuColors = staticCompositionLocalOf { LightZhixuPalette }

object ZhixuColors {
    val IsDark: Boolean
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.isDark

    val PaperBg: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.paperBg

    val PanelBg: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.panelBg

    val CanvasBg: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.canvasBg

    val SheetWhite: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.sheetWhite

    val InkPrimary: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.inkPrimary

    val InkMuted: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.inkMuted

    val InkSubtle: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.inkSubtle

    val Hairline: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.hairline

    val ButtonBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.buttonBorder

    val ShadowAmbient: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.shadowAmbient

    val ShadowSpot: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.shadowSpot

    val CinnabarRed: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.cinnabarRed

    val RedWash: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.redWash

    val RedWashBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.redWashBorder

    val NoticeBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.noticeBorder

    val LiveGreen: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.liveGreen

    val LiveGreenWash: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.liveGreenWash

    val LiveGreenBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.liveGreenBorder

    val PausedAmber: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.pausedAmber

    val PausedAmberWash: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.pausedAmberWash

    val PausedAmberBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.pausedAmberBorder

    // Paper annotation colors matching zhixu/library/papers.py {'yellow', 'blue', 'rose'}
    val HighlightYellow: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightYellow

    val HighlightYellowBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightYellowBorder

    val HighlightBlue: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightBlue

    val HighlightBlueBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightBlueBorder

    val HighlightRose: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightRose

    val HighlightRoseBorder: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.highlightRoseBorder

    val BrandInk: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.brandInk

    val BrandCinnabar: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.brandCinnabar

    val ChartStone: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.chartStone

    val ChartGridLine: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.chartGridLine

    val ChartBaseline: Color
        @Composable @ReadOnlyComposable get() = LocalZhixuColors.current.chartBaseline
}

private val ZhixuLightScheme = lightColorScheme(
    primary = LightZhixuPalette.cinnabarRed,
    onPrimary = Color.White,
    primaryContainer = LightZhixuPalette.redWash,
    onPrimaryContainer = LightZhixuPalette.cinnabarRed,
    secondary = LightZhixuPalette.inkMuted,
    onSecondary = Color.White,
    secondaryContainer = LightZhixuPalette.panelBg,
    onSecondaryContainer = LightZhixuPalette.inkPrimary,
    background = LightZhixuPalette.paperBg,
    onBackground = LightZhixuPalette.inkPrimary,
    surface = LightZhixuPalette.paperBg,
    onSurface = LightZhixuPalette.inkPrimary,
    surfaceVariant = LightZhixuPalette.panelBg,
    onSurfaceVariant = LightZhixuPalette.inkMuted,
    outline = LightZhixuPalette.buttonBorder,
    outlineVariant = LightZhixuPalette.hairline,
    error = LightZhixuPalette.cinnabarRed,
    onError = Color.White
)

private val ZhixuDarkScheme = darkColorScheme(
    primary = DarkZhixuPalette.cinnabarRed,
    onPrimary = Color.White,
    primaryContainer = DarkZhixuPalette.redWash,
    onPrimaryContainer = DarkZhixuPalette.cinnabarRed,
    secondary = DarkZhixuPalette.inkMuted,
    onSecondary = DarkZhixuPalette.paperBg,
    secondaryContainer = DarkZhixuPalette.panelBg,
    onSecondaryContainer = DarkZhixuPalette.inkPrimary,
    background = DarkZhixuPalette.paperBg,
    onBackground = DarkZhixuPalette.inkPrimary,
    surface = DarkZhixuPalette.paperBg,
    onSurface = DarkZhixuPalette.inkPrimary,
    surfaceVariant = DarkZhixuPalette.panelBg,
    onSurfaceVariant = DarkZhixuPalette.inkMuted,
    outline = DarkZhixuPalette.buttonBorder,
    outlineVariant = DarkZhixuPalette.hairline,
    error = DarkZhixuPalette.cinnabarRed,
    onError = Color.White
)

private fun buildZhixuTypography(palette: ZhixuPalette) = Typography(
    headlineMedium = TextStyle(
        fontFamily = ZhixuSerif,
        fontSize = 24.sp,
        lineHeight = 32.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.inkPrimary
    ),
    headlineSmall = TextStyle(
        fontFamily = ZhixuSerif,
        fontSize = 21.sp,
        lineHeight = 28.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.inkPrimary
    ),
    titleLarge = TextStyle(
        fontFamily = ZhixuSerif,
        fontSize = 20.sp,
        lineHeight = 27.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.inkPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = ZhixuSerif,
        fontSize = 16.5.sp,
        lineHeight = 23.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = (-0.2).sp,
        color = palette.inkPrimary
    ),
    titleSmall = TextStyle(
        fontSize = 14.5.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.SemiBold,
        color = palette.inkPrimary
    ),
    bodyLarge = TextStyle(
        fontSize = 15.5.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Normal,
        color = palette.inkPrimary
    ),
    bodyMedium = TextStyle(
        fontSize = 14.5.sp,
        lineHeight = 22.sp,
        fontWeight = FontWeight.Normal,
        color = palette.inkPrimary
    ),
    bodySmall = TextStyle(
        fontSize = 12.5.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.Normal,
        color = palette.inkMuted
    ),
    labelLarge = TextStyle(
        fontSize = 13.sp,
        lineHeight = 18.sp,
        fontWeight = FontWeight.SemiBold
    ),
    labelMedium = TextStyle(
        fontSize = 12.sp,
        lineHeight = 16.sp,
        fontWeight = FontWeight.Medium
    ),
    labelSmall = TextStyle(
        fontSize = 11.sp,
        lineHeight = 14.sp,
        fontWeight = FontWeight.Medium,
        color = palette.inkMuted
    )
)

@Composable
fun ZhixuTheme(
    darkTheme: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkZhixuPalette else LightZhixuPalette
    val colorScheme = if (darkTheme) ZhixuDarkScheme else ZhixuLightScheme
    CompositionLocalProvider(LocalZhixuColors provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = buildZhixuTypography(palette),
            content = content
        )
    }
}
