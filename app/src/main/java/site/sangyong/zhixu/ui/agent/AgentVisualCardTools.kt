package site.sangyong.zhixu.ui.agent

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Share2
import com.composables.icons.lucide.X
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import me.saket.telephoto.zoomable.DoubleClickToZoomListener
import me.saket.telephoto.zoomable.ZoomSpec
import me.saket.telephoto.zoomable.rememberZoomableState
import me.saket.telephoto.zoomable.zoomable
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

@Composable
internal fun VisualCardActionButtons(
    isExporting: Boolean,
    onExpand: () -> Unit,
    onSharePng: () -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ZhixuColors.PaperBg,
            border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(onClick = onExpand)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = Lucide.Maximize2,
                    contentDescription = "全屏缩放查看",
                    tint = ZhixuColors.InkMuted,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = ZhixuColors.PaperBg,
            border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(8.dp))
                .clickable(enabled = !isExporting, onClick = onSharePng)
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (isExporting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = ZhixuColors.CinnabarRed
                    )
                } else {
                    Icon(
                        imageVector = Lucide.Share2,
                        contentDescription = "导出高清 PNG 分享",
                        tint = ZhixuColors.InkMuted,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun VisualCardFullscreenDialog(
    title: String,
    subtitle: String?,
    isExporting: Boolean,
    onSharePng: () -> Unit,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit
) {
    val zoomState = rememberZoomableState(zoomSpec = ZoomSpec(maxZoomFactor = 4.0f))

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
                        text = subtitle?.takeIf { it.isNotBlank() } ?: "双指缩放或双击放大查看",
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
                    .zoomable(
                        state = zoomState,
                        onDoubleClick = DoubleClickToZoomListener.cycle()
                    )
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

internal fun composeCleanExportBitmap(
    rawContentBitmap: Bitmap,
    title: String,
    subtitle: String?,
    density: Float,
    isDark: Boolean = false
): Bitmap {
    val safeContent = if (rawContentBitmap.config == Bitmap.Config.HARDWARE) {
        rawContentBitmap.copy(Bitmap.Config.ARGB_8888, false)
    } else {
        rawContentBitmap
    }
    val d = density.coerceIn(1.5f, 4f)
    val outerPad = (20f * d).roundToInt()
    val cardPad = (16f * d).roundToInt()
    val contentW = safeContent.width.coerceAtLeast(360)
    val cardW = contentW + cardPad * 2

    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (isDark) "#EDE9E2" else "#1C1917")
        textSize = 16f * d
        typeface = Typeface.create(Typeface.SERIF, Typeface.BOLD)
    }
    val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (isDark) "#A8A198" else "#78716C")
        textSize = 11.5f * d
    }
    val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (isDark) "#736D66" else "#8A847C")
        textSize = 10.5f * d
        textAlign = Paint.Align.RIGHT
    }

    val cleanTitle = title.ifBlank { "知序研究图" }
    val cleanSub = subtitle?.trim().orEmpty()
    val titleHeight = (24f * d).roundToInt()
    val subHeight = if (cleanSub.isNotEmpty()) (18f * d).roundToInt() else 0
    val headerGap = (12f * d).roundToInt()
    val footerHeight = (20f * d).roundToInt()

    val cardH = cardPad + titleHeight + subHeight + headerGap + safeContent.height + footerHeight + cardPad
    val totalW = cardW + outerPad * 2
    val totalH = cardH + outerPad * 2

    val out = Bitmap.createBitmap(totalW, totalH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(android.graphics.Color.parseColor(if (isDark) "#141312" else "#FBF8F3"))

    val cardRect = RectF(
        outerPad.toFloat(),
        outerPad.toFloat(),
        (outerPad + cardW).toFloat(),
        (outerPad + cardH).toFloat()
    )
    val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (isDark) "#1E1C1A" else "#FFFFFF")
        style = Paint.Style.FILL
    }
    val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.parseColor(if (isDark) "#332F2B" else "#E6E0D6")
        style = Paint.Style.STROKE
        strokeWidth = 1f * d
    }
    val corner = 14f * d
    canvas.drawRoundRect(cardRect, corner, corner, cardBgPaint)
    canvas.drawRoundRect(cardRect, corner, corner, cardBorderPaint)

    val textX = (outerPad + cardPad).toFloat()
    var curY = outerPad + cardPad + titlePaint.textSize
    canvas.drawText(cleanTitle, textX, curY, titlePaint)
    if (cleanSub.isNotEmpty()) {
        curY += 18f * d
        canvas.drawText(cleanSub.take(72), textX, curY, subPaint)
    }

    val contentTop = outerPad + cardPad + titleHeight + subHeight + headerGap
    canvas.drawBitmap(safeContent, textX, contentTop.toFloat(), null)

    val footerY = (outerPad + cardH - cardPad).toFloat()
    canvas.drawText("知序 · Zhixu", (outerPad + cardW - cardPad).toFloat(), footerY, footerPaint)
    return out
}

internal suspend fun saveAndShareVisualPng(
    context: Context,
    title: String,
    subtitle: String?,
    rawBitmap: Bitmap,
    density: Float,
    isDark: Boolean = false
) {
    val file = withContext(Dispatchers.IO) {
        val composed = composeCleanExportBitmap(rawBitmap, title, subtitle, density, isDark)
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val safeBase = title.replace(Regex("[^a-zA-Z0-9\\u4e00-\\u9fa5_-]+"), "_").trim('_').ifBlank { "zhixu_visual" }.take(36)
        val outFile = File(dir, "${safeBase}_${System.currentTimeMillis() % 100000}.png")
        FileOutputStream(outFile).use { fos ->
            composed.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        composed.recycle()
        outFile
    }
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, title)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "分享高清图片"))
}
