package site.sangyong.zhixu.data.pdf

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode

/**
 * Pure helper functions for PDF eye-care color filters (Zero backend dependency).
 */
object PdfColorFilterUtils {

    fun resolveEffectiveMode(
        mode: PdfColorFilterMode,
        isAppDark: Boolean
    ): PdfColorFilterMode = when (mode) {
        PdfColorFilterMode.FOLLOW_THEME -> if (isAppDark) PdfColorFilterMode.NIGHT else PdfColorFilterMode.ORIGINAL
        else -> mode
    }

    /**
     * Returns a 4x5 row-major ColorMatrix array for Android / Compose ColorMatrix,
     * or null when no transformation is needed (original colors).
     */
    fun colorMatrixValues(effectiveMode: PdfColorFilterMode): FloatArray? = when (effectiveMode) {
        PdfColorFilterMode.SEPIA -> floatArrayOf(
            0.96f, 0f, 0f, 0f, 0f,
            0f, 0.92f, 0f, 0f, 0f,
            0f, 0f, 0.82f, 0f, 0f,
            0f, 0f, 0f, 1f, 0f
        )
        PdfColorFilterMode.NIGHT -> floatArrayOf(
            -0.792f, 0f, 0f, 0f, 228f,
            0f, -0.776f, 0f, 0f, 222f,
            0f, 0f, -0.745f, 0f, 212f,
            0f, 0f, 0f, 1f, 0f
        )
        PdfColorFilterMode.ORIGINAL,
        PdfColorFilterMode.FOLLOW_THEME -> null
    }

    fun colorFilterFor(effectiveMode: PdfColorFilterMode): ColorFilter? {
        val values = colorMatrixValues(effectiveMode) ?: return null
        return ColorFilter.colorMatrix(ColorMatrix(values))
    }

    fun pageSurfaceColor(effectiveMode: PdfColorFilterMode): Color = when (effectiveMode) {
        PdfColorFilterMode.SEPIA -> Color(0xFFF5EBD1)
        PdfColorFilterMode.NIGHT -> Color(0xFF1A1816)
        PdfColorFilterMode.ORIGINAL,
        PdfColorFilterMode.FOLLOW_THEME -> Color.White
    }
}
