package site.sangyong.zhixu

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import site.sangyong.zhixu.data.pdf.PdfColorFilterUtils
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import kotlin.math.roundToInt

class ThemeAndPdfFilterTest {

    @Test
    fun `theme mode parses keys and falls back to system`() {
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromKey(null))
        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromKey("unknown"))
        assertEquals(AppThemeMode.LIGHT, AppThemeMode.fromKey("light"))
        assertEquals(AppThemeMode.DARK, AppThemeMode.fromKey("dark"))
    }

    @Test
    fun `pdf filter mode parses keys and falls back to original`() {
        assertEquals(PdfColorFilterMode.ORIGINAL, PdfColorFilterMode.fromKey(null))
        assertEquals(PdfColorFilterMode.ORIGINAL, PdfColorFilterMode.fromKey("bad"))
        assertEquals(PdfColorFilterMode.SEPIA, PdfColorFilterMode.fromKey("sepia"))
        assertEquals(PdfColorFilterMode.NIGHT, PdfColorFilterMode.fromKey("night"))
        assertEquals(PdfColorFilterMode.FOLLOW_THEME, PdfColorFilterMode.fromKey("follow_theme"))
    }

    @Test
    fun `follow theme resolves to night when dark and original when light`() {
        assertEquals(
            PdfColorFilterMode.NIGHT,
            PdfColorFilterUtils.resolveEffectiveMode(PdfColorFilterMode.FOLLOW_THEME, isAppDark = true)
        )
        assertEquals(
            PdfColorFilterMode.ORIGINAL,
            PdfColorFilterUtils.resolveEffectiveMode(PdfColorFilterMode.FOLLOW_THEME, isAppDark = false)
        )
        assertEquals(
            PdfColorFilterMode.SEPIA,
            PdfColorFilterUtils.resolveEffectiveMode(PdfColorFilterMode.SEPIA, isAppDark = true)
        )
        assertEquals(
            PdfColorFilterMode.NIGHT,
            PdfColorFilterUtils.resolveEffectiveMode(PdfColorFilterMode.NIGHT, isAppDark = false)
        )
    }

    @Test
    fun `color matrix transforms white and black accurately across modes`() {
        assertNull(PdfColorFilterUtils.colorMatrixValues(PdfColorFilterMode.ORIGINAL))
        assertNull(PdfColorFilterUtils.colorMatrixValues(PdfColorFilterMode.FOLLOW_THEME))

        val sepia = PdfColorFilterUtils.colorMatrixValues(PdfColorFilterMode.SEPIA)
        assertNotNull(sepia)
        val sepiaWhite = applyMatrix(sepia!!, 255f, 255f, 255f)
        assertEquals(245, sepiaWhite[0])
        assertEquals(235, sepiaWhite[1])
        assertEquals(209, sepiaWhite[2])
        val sepiaBlack = applyMatrix(sepia, 0f, 0f, 0f)
        assertEquals(0, sepiaBlack[0])
        assertEquals(0, sepiaBlack[1])
        assertEquals(0, sepiaBlack[2])

        val night = PdfColorFilterUtils.colorMatrixValues(PdfColorFilterMode.NIGHT)
        assertNotNull(night)
        val nightWhite = applyMatrix(night!!, 255f, 255f, 255f)
        assertEquals(26, nightWhite[0])
        assertEquals(24, nightWhite[1])
        assertEquals(22, nightWhite[2])
        val nightBlack = applyMatrix(night, 0f, 0f, 0f)
        assertEquals(228, nightBlack[0])
        assertEquals(222, nightBlack[1])
        assertEquals(212, nightBlack[2])
    }

    private fun applyMatrix(m: FloatArray, r: Float, g: Float, b: Float): IntArray {
        val outR = (m[0] * r + m[1] * g + m[2] * b + m[4]).roundToInt().coerceIn(0, 255)
        val outG = (m[5] * r + m[6] * g + m[7] * b + m[9]).roundToInt().coerceIn(0, 255)
        val outB = (m[10] * r + m[11] * g + m[12] * b + m[14]).roundToInt().coerceIn(0, 255)
        return intArrayOf(outR, outG, outB)
    }
}
