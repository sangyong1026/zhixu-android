package site.sangyong.zhixu.ui.importpdf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Sparkles
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.cache.OfflineCacheManager

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ShareImportBottomSheet(
    viewModel: ShareImportViewModel,
    onDismiss: () -> Unit,
    onSendToAi: (() -> Unit)? = null,
    onImported: (paperId: String, title: String, pages: Int, duplicate: Boolean, openNow: Boolean) -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ZhixuColors.PaperBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("导入 PDF 到知序资料库", style = MaterialTheme.typography.titleMedium)

            if (state.isPreparing) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                }
            } else {
                Text(
                    text = "文件名：${state.originalFileName} · ${OfflineCacheManager.formatBytes(state.fileSizeBytes)} · ${state.pageCount} 页",
                    style = MaterialTheme.typography.bodySmall
                )

                Text("论文显示标题（支持导入时直接修改）", style = MaterialTheme.typography.labelMedium, color = ZhixuColors.InkMuted)
                OutlinedTextField(
                    value = state.editableTitle,
                    onValueChange = viewModel::updateTitle,
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3,
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    )
                )

                Text("归档分类", style = MaterialTheme.typography.labelMedium, color = ZhixuColors.InkMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ShareCatChip(
                        label = "未分类",
                        selected = state.selectedCategoryId == null,
                        onClick = { viewModel.selectCategory(null) }
                    )
                    state.categories.forEach { cat ->
                        ShareCatChip(
                            label = cat.name,
                            selected = state.selectedCategoryId == cat.id,
                            onClick = { viewModel.selectCategory(cat.id) }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ZhixuColors.PanelBg,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Lucide.Download, contentDescription = null, tint = ZhixuColors.InkPrimary, modifier = Modifier.size(16.dp))
                            Text("导入后立即缓存离线（无网也能继续读）", fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        }
                        Switch(
                            checked = state.cacheOffline,
                            onCheckedChange = { viewModel.toggleCacheOffline() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = ZhixuColors.LiveGreen
                            )
                        )
                    }
                }

                if (state.error != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = ZhixuColors.RedWash,
                        border = BorderStroke(1.dp, ZhixuColors.NoticeBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(15.dp))
                            Text(state.error!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ZhixuLightButton(
                        onClick = { viewModel.submitImport(openAfterImport = false, onSuccess = onImported) },
                        enabled = !state.isUploading && state.tempPdfFile != null,
                        chromeHeight = 42.dp,
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Text("仅加入资料库", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }

                    ZhixuPrimaryButton(
                        onClick = { viewModel.submitImport(openAfterImport = true, onSuccess = onImported) },
                        enabled = !state.isUploading && state.tempPdfFile != null,
                        fillWidth = true,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (state.isUploading) {
                            CircularProgressIndicator(modifier = Modifier.size(15.dp), strokeWidth = 2.dp, color = Color.White)
                            Text("正在上传…", fontWeight = FontWeight.SemiBold)
                        } else {
                            Text("导入并开始阅读", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                if (onSendToAi != null) {
                    ZhixuLightButton(
                        onClick = onSendToAi,
                        enabled = !state.isUploading && state.tempPdfFile != null,
                        activeTint = true,
                        chromeHeight = 38.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Lucide.Sparkles, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("不入库，直接发给 AI 助手分析", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ShareCatChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
        border = BorderStroke(1.dp, if (selected) ZhixuColors.RedWashBorder else Color.Transparent),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        )
    }
}
