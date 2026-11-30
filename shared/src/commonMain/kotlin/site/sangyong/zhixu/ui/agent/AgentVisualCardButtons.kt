package site.sangyong.zhixu.ui.agent

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Share2
import site.sangyong.zhixu.core.theme.ZhixuColors

@Composable
fun VisualCardActionButtons(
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
