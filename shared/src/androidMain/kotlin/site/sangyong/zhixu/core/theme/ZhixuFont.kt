package site.sangyong.zhixu.core.theme

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import site.sangyong.zhixu.shared.R

actual val ZhixuSerif: FontFamily = FontFamily(
    Font(R.font.zhixu_serif_medium, FontWeight.Normal),
    Font(R.font.zhixu_serif_medium, FontWeight.Medium),
    Font(R.font.zhixu_serif_medium, FontWeight.SemiBold),
    Font(R.font.zhixu_serif_bold, FontWeight.Bold)
)
