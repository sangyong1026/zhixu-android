@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package site.sangyong.zhixu.core.theme

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.platform.Font
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSBundle
import platform.Foundation.NSData
import platform.Foundation.dataWithContentsOfFile
import platform.posix.memcpy

private fun loadBundledSerifBytes(): ByteArray? = runCatching {
    val path = NSBundle.mainBundle.pathForResource("zhixu_serif_bold", ofType = "ttf") ?: return null
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    val len = data.length.toInt()
    if (len <= 0) return null
    ByteArray(len).also { out ->
        out.usePinned { pinned ->
            memcpy(pinned.addressOf(0), data.bytes, data.length)
        }
    }
}.getOrNull()

actual val ZhixuSerif: FontFamily = run {
    val bytes = loadBundledSerifBytes()
    if (bytes != null) {
        FontFamily(
            Font(identity = "StudySerif-Normal", data = bytes, weight = FontWeight.Normal),
            Font(identity = "StudySerif-Medium", data = bytes, weight = FontWeight.Medium),
            Font(identity = "StudySerif-SemiBold", data = bytes, weight = FontWeight.SemiBold),
            Font(identity = "StudySerif-Bold", data = bytes, weight = FontWeight.Bold)
        )
    } else {
        FontFamily.Serif
    }
}
