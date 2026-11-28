package site.sangyong.zhixu.ui.settings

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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronLeft
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.cache.CacheCategory
import site.sangyong.zhixu.data.cache.OfflineCacheManager

@Composable
fun StorageScreen(
    viewModel: StorageViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    var selectedPaths by remember { mutableStateOf<Set<String>>(emptySet()) }
    var expandedCategories by remember { mutableStateOf(CacheCategory.entries.toSet()) }
    var confirmDeleteSelected by remember { mutableStateOf(false) }
    var confirmClearAll by remember { mutableStateOf(false) }

    val availablePathSet = remember(state.cachedFiles) { state.cachedFiles.map { it.path }.toSet() }
    LaunchedEffect(availablePathSet) {
        selectedPaths = selectedPaths.intersect(availablePathSet)
    }

    val grouped = remember(state.cachedFiles) {
        CacheCategory.entries.mapNotNull { cat ->
            val list = state.cachedFiles.filter { it.category == cat }
            if (list.isEmpty()) null else cat to list
        }
    }
    val selectedItems = remember(state.cachedFiles, selectedPaths) {
        state.cachedFiles.filter { it.path in selectedPaths }
    }
    val selectedBytes = remember(selectedItems) { selectedItems.sumOf { it.sizeBytes } }
    val allSelected = state.cachedFiles.isNotEmpty() && selectedPaths.size == state.cachedFiles.size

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
                .height(52.dp)
                .padding(start = 4.dp, end = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ZhixuIconButton(
                    icon = Lucide.ChevronLeft,
                    contentDescription = "返回",
                    onClick = onBack
                )
                Text("存储与缓存管理", style = MaterialTheme.typography.titleLarge)
            }
            if (state.cachedFiles.isNotEmpty()) {
                ZhixuLightButton(
                    onClick = { confirmClearAll = true },
                    enabled = !state.isDeleting,
                    activeTint = true,
                    chromeHeight = 34.dp,
                    contentPadding = PaddingValues(horizontal = 10.dp)
                ) {
                    Text("全部清空", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        ZhixuHairline()

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.feedbackMessage != null) {
                item(key = "feedback") {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZhixuColors.LiveGreenWash,
                        border = BorderStroke(1.dp, ZhixuColors.LiveGreenBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = state.feedbackMessage!!,
                                fontSize = 12.5.sp,
                                color = ZhixuColors.LiveGreen,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Lucide.X,
                                contentDescription = "关闭提示",
                                tint = ZhixuColors.LiveGreen,
                                modifier = Modifier
                                    .size(16.dp)
                                    .clickable { viewModel.clearFeedback() }
                            )
                        }
                    }
                }
            }

            item(key = "overview") {
                ZhixuCard {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("本机缓存占用总览", style = MaterialTheme.typography.titleSmall)
                            Text(
                                text = OfflineCacheManager.formatBytes(state.stats.totalBytes),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = ZhixuColors.CinnabarRed
                            )
                        }
                        ZhixuHairline()
                        OverviewStatRow("离线论文", state.stats.paperCount, "篇", state.stats.paperBytes)
                        OverviewStatRow("讲稿缓存", state.stats.speakerCount, "份", state.stats.speakerBytes)
                        OverviewStatRow("演示 PDF 预览", state.stats.exportCount, "份", state.stats.exportBytes)
                        OverviewStatRow("临时与安装包缓存", state.stats.tempCount, "项", state.stats.tempBytes)
                    }
                }
            }

            item(key = "list_header") {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "按分类与单文件精确勾选",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = ZhixuColors.InkMuted
                    )
                    if (state.cachedFiles.isNotEmpty()) {
                        ZhixuLightButton(
                            onClick = {
                                selectedPaths = if (allSelected) emptySet() else availablePathSet
                            },
                            chromeHeight = 30.dp,
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) {
                            Text(if (allSelected) "取消全选" else "全选", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            when {
                state.isLoading -> {
                    item(key = "loading") {
                        Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        }
                    }
                }
                state.cachedFiles.isEmpty() -> {
                    item(key = "empty") {
                        ZhixuCard {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("本机暂无可清理的缓存文件", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "离线缓存的论文、同步讲稿、演示预览与下载的安装包会集中显示在这里。",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
                else -> {
                    grouped.forEach { (category, catItems) ->
                        val catPaths = catItems.map { it.path }.toSet()
                        val catAllChecked = catPaths.all { it in selectedPaths }
                        val catBytes = catItems.sumOf { it.sizeBytes }
                        val isExpanded = category in expandedCategories

                        item(key = "cat_${category.name}") {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = ZhixuColors.SheetWhite,
                                border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            expandedCategories = if (isExpanded) {
                                                expandedCategories - category
                                            } else {
                                                expandedCategories + category
                                            }
                                        }
                                        .padding(start = 4.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = catAllChecked,
                                        onCheckedChange = { checked ->
                                            selectedPaths = if (checked) {
                                                selectedPaths + catPaths
                                            } else {
                                                selectedPaths - catPaths
                                            }
                                        },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = ZhixuColors.CinnabarRed,
                                            uncheckedColor = ZhixuColors.InkMuted
                                        )
                                    )
                                    Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                        Text(
                                            text = category.label,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = ZhixuColors.InkPrimary
                                        )
                                        Text(
                                            text = "${catItems.size} 项 · ${OfflineCacheManager.formatBytes(catBytes)} · ${category.description}",
                                            fontSize = 11.5.sp,
                                            color = ZhixuColors.InkMuted,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Icon(
                                        imageVector = if (isExpanded) Lucide.ChevronUp else Lucide.ChevronDown,
                                        contentDescription = if (isExpanded) "收起" else "展开",
                                        tint = ZhixuColors.InkMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        if (isExpanded) {
                            items(catItems, key = { it.path }) { fileItem ->
                                val checked = fileItem.path in selectedPaths
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (checked) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
                                    border = BorderStroke(
                                        0.6.dp,
                                        if (checked) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 12.dp)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            selectedPaths = if (checked) {
                                                selectedPaths - fileItem.path
                                            } else {
                                                selectedPaths + fileItem.path
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(start = 2.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Checkbox(
                                            checked = checked,
                                            onCheckedChange = { next ->
                                                selectedPaths = if (next) {
                                                    selectedPaths + fileItem.path
                                                } else {
                                                    selectedPaths - fileItem.path
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(
                                                checkedColor = ZhixuColors.CinnabarRed,
                                                uncheckedColor = ZhixuColors.InkMuted
                                            )
                                        )
                                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                            Text(
                                                text = fileItem.displayName,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium,
                                                color = ZhixuColors.InkPrimary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = fileItem.subtitle,
                                                fontSize = 11.sp,
                                                color = ZhixuColors.InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        Text(
                                            text = OfflineCacheManager.formatBytes(fileItem.sizeBytes),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (checked) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        ZhixuHairline()

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(ZhixuColors.SheetWhite)
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (selectedItems.isEmpty()) "请选择要清理的缓存项" else "已选 ${selectedItems.size} 项",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkPrimary
                )
                Text(
                    text = if (selectedItems.isEmpty()) "不影响云端文献、批注与账号数据" else "可释放 ${OfflineCacheManager.formatBytes(selectedBytes)}",
                    fontSize = 11.5.sp,
                    color = if (selectedItems.isEmpty()) ZhixuColors.InkMuted else ZhixuColors.CinnabarRed
                )
            }
            ZhixuPrimaryButton(
                onClick = { confirmDeleteSelected = true },
                enabled = selectedItems.isNotEmpty() && !state.isDeleting,
                chromeHeight = 38.dp
            ) {
                if (state.isDeleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = ZhixuColors.SheetWhite
                    )
                } else {
                    Icon(Lucide.Trash2, contentDescription = null, modifier = Modifier.size(14.dp))
                }
                Text(if (state.isDeleting) "清理中…" else "删除所选", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("确认删除所选缓存？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "确定删除已选的 ${selectedItems.size} 个本地缓存文件（共 ${OfflineCacheManager.formatBytes(selectedBytes)}）？离线论文清理后可随时从云端重新打开或下载。",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val toDelete = selectedPaths
                        confirmDeleteSelected = false
                        selectedPaths = emptySet()
                        viewModel.deleteSelected(toDelete)
                    }
                ) {
                    Text("确认删除", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("全部清空本机缓存？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "将清空全部 ${state.cachedFiles.size} 项本地缓存（共 ${OfflineCacheManager.formatBytes(state.stats.totalBytes)}），云端文献与个人批注不受影响。",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmClearAll = false
                        selectedPaths = emptySet()
                        viewModel.clearAll()
                    }
                ) {
                    Text("确认全清", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }
}

@Composable
private fun OverviewStatRow(label: String, count: Int, unit: String, bytes: Long) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label（$count $unit）", style = MaterialTheme.typography.bodySmall)
        Text(
            text = OfflineCacheManager.formatBytes(bytes),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = ZhixuColors.InkPrimary
        )
    }
}
