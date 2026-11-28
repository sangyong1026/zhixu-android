package site.sangyong.zhixu.ui.agent

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.BookOpen
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.FileText
import com.composables.icons.lucide.FolderOpen
import com.composables.icons.lucide.Highlighter
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Paperclip
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.Trash2
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import site.sangyong.zhixu.data.model.AGENT_VISUAL_INTENT_FLOWCHART
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.researchLayoutDisplayName
import site.sangyong.zhixu.data.repository.ZhixuRepository

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AgentAttachmentSheet(
    state: AgentUiState,
    repo: ZhixuRepository,
    coordinator: AgentSessionCoordinator,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by remember { mutableIntStateOf(0) } // 0: 论文, 1: 批注, 2: 手机文件与我的附件
    var overview by remember { mutableStateOf<ReadingOverviewResponse?>(null) }
    var overviewLoading by remember { mutableStateOf(true) }
    var overviewError by remember { mutableStateOf<String?>(null) }
    var paperQuery by remember { mutableStateOf("") }
    var editingPagesForPaper by remember { mutableStateOf<PaperDto?>(null) }
    var pageRangeInput by remember { mutableStateOf("") }
    var pageRangeError by remember { mutableStateOf<String?>(null) }
    var noteFilterPaperId by remember { mutableStateOf<String?>(null) }

    val multiFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            coordinator.uploadAndAttachUris(context, uris)
        }
    }

    LaunchedEffect(Unit) {
        coordinator.loadMyFiles()
        overviewLoading = true
        runCatching { repo.getReadingOverview() }
            .onSuccess {
                overview = it
                overviewLoading = false
            }
            .onFailure {
                overviewError = repo.network.formatThrowable(it)
                overviewLoading = false
            }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = ZhixuColors.PaperBg
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 16.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "添加上下文与附件",
                    fontFamily = ZhixuSerif,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ZhixuColors.InkPrimary
                )
                ZhixuLightButton(
                    onClick = onDismiss,
                    softBackground = true,
                    chromeHeight = 32.dp
                ) {
                    Text("完成", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Output mode selector (Auto / Interactive Flowchart / Negotiated v4 Research Cards)
            val flowchartOn = state.visualIntent == AGENT_VISUAL_INTENT_FLOWCHART
            val activeResearchLayout = if (flowchartOn) null else state.researchLayout
            val outputChoices = buildList {
                add("auto" to "自动")
                add(AGENT_VISUAL_INTENT_FLOWCHART to "交互流程图")
                state.availableResearchLayouts.forEach { layout ->
                    add("research:$layout" to researchLayoutDisplayName(layout))
                }
            }
            val selectedOutputKey = when {
                flowchartOn -> AGENT_VISUAL_INTENT_FLOWCHART
                activeResearchLayout != null -> "research:$activeResearchLayout"
                else -> "auto"
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (selectedOutputKey != "auto") ZhixuColors.RedWash.copy(alpha = 0.72f) else ZhixuColors.PanelBg.copy(alpha = 0.72f),
                border = BorderStroke(
                    width = 0.7.dp,
                    color = if (selectedOutputKey != "auto") ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "输出卡片方式",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ZhixuColors.InkPrimary
                        )
                        Text(
                            text = when {
                                flowchartOn -> "流程图展示步骤与分支"
                                activeResearchLayout == "data_table" -> "优先返回可排序对比表格"
                                activeResearchLayout == "tabs" -> "优先以页签对比平行方案"
                                activeResearchLayout == "accordion" -> "优先以折叠卡展示连续推导"
                                activeResearchLayout == "timeline" -> "优先以时间轴梳理演进脉络"
                                else -> "由助手按任务自动选择"
                            },
                            fontSize = 11.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        outputChoices.forEach { (key, label) ->
                            val isSelected = key == selectedOutputKey
                            Surface(
                                shape = CircleShape,
                                color = if (isSelected) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
                                border = BorderStroke(
                                    0.7.dp,
                                    if (isSelected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                                ),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable {
                                        when {
                                            key == "auto" -> {
                                                coordinator.setFlowchartIntent(false)
                                                coordinator.clearResearchLayout()
                                            }
                                            key == AGENT_VISUAL_INTENT_FLOWCHART -> {
                                                coordinator.setFlowchartIntent(true)
                                            }
                                            key.startsWith("research:") -> {
                                                coordinator.setResearchLayout(key.removePrefix("research:"))
                                            }
                                        }
                                    }
                            ) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Tab selector
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    Triple(0, "资料库论文 (${state.attachedPapers.size}/3)", Lucide.BookOpen),
                    Triple(1, "批注 (${state.attachedAnnotations.size}/20)", Lucide.Highlighter),
                    Triple(2, "私有附件 (${state.attachedFiles.size}/8)", Lucide.Paperclip)
                ).forEach { (idx, label, icon) ->
                    val sel = selectedTab == idx
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (sel) ZhixuColors.RedWash else ZhixuColors.PanelBg,
                        border = BorderStroke(0.7.dp, if (sel) ZhixuColors.RedWashBorder else Color.Transparent),
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { selectedTab = idx }
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = if (sel) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted
                            )
                            Text(
                                text = label,
                                fontSize = 11.sp,
                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                color = if (sel) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            when (selectedTab) {
                0 -> {
                    OutlinedTextField(
                        value = paperQuery,
                        onValueChange = { paperQuery = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        placeholder = { Text("搜索论文标题…", fontSize = 13.sp) },
                        leadingIcon = { Icon(Lucide.Search, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = ZhixuColors.CinnabarRed,
                            unfocusedBorderColor = ZhixuColors.Hairline,
                            focusedContainerColor = ZhixuColors.SheetWhite,
                            unfocusedContainerColor = ZhixuColors.SheetWhite
                        )
                    )

                    if (overviewLoading) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        }
                    } else if (overviewError != null) {
                        Text(overviewError!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                    } else {
                        val allPapers = overview?.papers.orEmpty()
                        val catMap = overview?.categories?.associate { it.id to it.name }.orEmpty()
                        val q = paperQuery.trim().lowercase()
                        val filtered = allPapers.filter {
                            q.isEmpty() || it.title.lowercase().contains(q)
                        }
                        val attachedMap = state.attachedPapers.associateBy { it.paperId }

                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(filtered, key = { it.id }) { paper ->
                                val picked = attachedMap[paper.id]
                                val isPicked = picked != null
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isPicked) ZhixuColors.RedWash.copy(alpha = 0.55f) else ZhixuColors.SheetWhite,
                                    border = BorderStroke(1.dp, if (isPicked) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            if (isPicked) {
                                                coordinator.removePaper(paper.id)
                                            } else {
                                                coordinator.updatePaperPages(paper.id, paper.title, paper.pages, emptyList())
                                            }
                                        }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Checkbox(
                                            checked = isPicked,
                                            onCheckedChange = { checked ->
                                                if (checked) {
                                                    coordinator.updatePaperPages(paper.id, paper.title, paper.pages, emptyList())
                                                } else {
                                                    coordinator.removePaper(paper.id)
                                                }
                                            },
                                            colors = CheckboxDefaults.colors(checkedColor = ZhixuColors.CinnabarRed)
                                        )
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Text(
                                                text = paper.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "${paper.categoryId?.let { catMap[it] } ?: "未分类"} · ${paper.pages} 页" +
                                                    if (picked != null) {
                                                        " · ${if (picked.selectedPages.isEmpty()) "整篇" else "第 ${AgentPageRangeParser.format(picked.selectedPages)} 页"}"
                                                    } else "",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                        ZhixuLightButton(
                                            onClick = {
                                                editingPagesForPaper = paper
                                                pageRangeInput = picked?.selectedPages?.let { AgentPageRangeParser.format(it) }.orEmpty()
                                                pageRangeError = null
                                            },
                                            chromeHeight = 32.dp,
                                            contentPadding = PaddingValues(horizontal = 10.dp)
                                        ) {
                                            Text(if (picked?.selectedPages?.isNotEmpty() == true) "改页码" else "挑页码", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val notes = overview?.notes.orEmpty()
                    val papers = overview?.papers.orEmpty()
                    val paperTitleMap = papers.associate { it.id to it.title }
                    val attachedAnnMap = state.attachedAnnotations.associateBy { it.annotationId }

                    if (overviewLoading) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        }
                    } else if (notes.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Text("资料库里暂无个人批注，可先在阅读 PDF 时划词批注。", style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        val notePapers = papers.filter { p -> notes.any { it.document == p.id } }
                        if (notePapers.size > 1) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChipPill("全部论文", selected = noteFilterPaperId == null) {
                                    noteFilterPaperId = null
                                }
                                notePapers.forEach { p ->
                                    FilterChipPill(
                                        label = p.title.take(14),
                                        selected = noteFilterPaperId == p.id
                                    ) {
                                        noteFilterPaperId = p.id
                                    }
                                }
                            }
                        }

                        val visibleNotes = notes.filter { noteFilterPaperId == null || it.document == noteFilterPaperId }
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(visibleNotes, key = { it.id }) { note ->
                                val picked = attachedAnnMap[note.id]
                                val isPicked = picked != null
                                val pTitle = paperTitleMap[note.document] ?: "论文"
                                val chipModel = SelectedAnnotationChip(
                                    annotationId = note.id,
                                    paperId = note.document,
                                    paperTitle = pTitle,
                                    page = note.page,
                                    quote = note.quote,
                                    noteText = note.text,
                                    includeUnderstanding = note.text.isNotBlank()
                                )
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isPicked) ZhixuColors.RedWash.copy(alpha = 0.55f) else ZhixuColors.SheetWhite,
                                    border = BorderStroke(1.dp, if (isPicked) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { coordinator.toggleAnnotation(chipModel) }
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Checkbox(
                                                checked = isPicked,
                                                onCheckedChange = { coordinator.toggleAnnotation(chipModel) },
                                                colors = CheckboxDefaults.colors(checkedColor = ZhixuColors.CinnabarRed)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(pTitle, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("第 ${note.page} 页", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                        if (note.quote.isNotBlank()) {
                                            Text(
                                                text = "“${note.quote}”",
                                                fontSize = 12.sp,
                                                fontStyle = FontStyle.Italic,
                                                color = ZhixuColors.InkMuted,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                        if (note.text.isNotBlank()) {
                                            Text(
                                                text = note.text,
                                                fontSize = 13.sp,
                                                color = ZhixuColors.InkPrimary,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (isPicked) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("发给 AI 时附带个人理解", fontSize = 12.sp, color = ZhixuColors.InkMuted)
                                                    Switch(
                                                        checked = picked.includeUnderstanding,
                                                        onCheckedChange = {
                                                            coordinator.updateAnnotationUnderstanding(note.id, it)
                                                        },
                                                        colors = SwitchDefaults.colors(
                                                            checkedThumbColor = Color.White,
                                                            checkedTrackColor = ZhixuColors.CinnabarRed
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                2 -> {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ZhixuColors.PanelBg,
                        border = BorderStroke(1.dp, ZhixuColors.Hairline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("我的私有附件", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "仅当前账号可见 · 已用 ${OfflineCacheManager.formatBytes(state.myFilesTotalBytes)} / 250 MB",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                                ZhixuPrimaryButton(
                                    onClick = {
                                        multiFilePicker.launch(arrayOf("*/*"))
                                    },
                                    enabled = !state.isUploadingFile,
                                    chromeHeight = 36.dp
                                ) {
                                    if (state.isUploadingFile) {
                                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = Color.White)
                                        Text("上传中…", fontSize = 12.sp)
                                    } else {
                                        Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Text("上传本地文件", fontSize = 12.sp)
                                    }
                                }
                            }
                            Text(
                                text = "支持 PDF、Word(.docx)、Excel(.xlsx)、CSV/TSV、TXT、MD、JSON、ZIP、Python 与图片，单文件最大 10 MB，单次对话最多 8 个。",
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }

                    if (state.isLoadingMyFiles) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = ZhixuColors.CinnabarRed)
                        }
                    } else if (state.myFiles.isEmpty()) {
                        Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Lucide.FolderOpen, contentDescription = null, tint = ZhixuColors.InkSubtle, modifier = Modifier.size(28.dp))
                                Text("还没有私有附件，点上方按钮上传或从其他 App 分享到知序。", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    } else {
                        val attachedIds = state.attachedFiles.map { it.id }.toSet()
                        LazyColumn(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(state.myFiles, key = { it.id }) { file ->
                                val isPicked = file.id in attachedIds
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isPicked) ZhixuColors.RedWash.copy(alpha = 0.55f) else ZhixuColors.SheetWhite,
                                    border = BorderStroke(1.dp, if (isPicked) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { coordinator.toggleAttachedFile(file) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Checkbox(
                                            checked = isPicked,
                                            onCheckedChange = { coordinator.toggleAttachedFile(file) },
                                            colors = CheckboxDefaults.colors(checkedColor = ZhixuColors.CinnabarRed)
                                        )
                                        Icon(Lucide.FileText, contentDescription = null, modifier = Modifier.size(16.dp), tint = ZhixuColors.InkMuted)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = file.name,
                                                style = MaterialTheme.typography.titleSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = OfflineCacheManager.formatBytes(file.size),
                                                style = MaterialTheme.typography.labelSmall
                                            )
                                        }
                                        ZhixuIconButton(
                                            icon = Lucide.Trash2,
                                            contentDescription = "删除附件",
                                            tint = ZhixuColors.InkMuted,
                                            onClick = { coordinator.deleteMyFile(file.id) }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Inline Page-Range Picker Dialog for a selected paper
    val targetPaper = editingPagesForPaper
    if (targetPaper != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { editingPagesForPaper = null },
            containerColor = ZhixuColors.PaperBg,
            title = { Text("指定阅读页码", style = MaterialTheme.typography.titleMedium) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "${targetPaper.title}（共 ${targetPaper.pages} 页）",
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    OutlinedTextField(
                        value = pageRangeInput,
                        onValueChange = { pageRangeInput = it; pageRangeError = null },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("页码范围（留空表示整篇）") },
                        placeholder = { Text("例如 1-3, 5, 8-10") },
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
                    if (pageRangeError != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Lucide.CircleAlert, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZhixuColors.CinnabarRed)
                            Text(pageRangeError!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                        }
                    }
                }
            },
            confirmButton = {
                ZhixuPrimaryButton(onClick = {
                    val parsed = AgentPageRangeParser.parse(pageRangeInput, targetPaper.pages)
                    parsed.onSuccess { pages ->
                        coordinator.updatePaperPages(targetPaper.id, targetPaper.title, targetPaper.pages, pages)
                        editingPagesForPaper = null
                    }.onFailure { err ->
                        pageRangeError = err.message
                    }
                }) {
                    Icon(Lucide.Check, contentDescription = null, modifier = Modifier.size(14.dp))
                    Text("确定")
                }
            },
            dismissButton = {
                ZhixuLightButton(onClick = { editingPagesForPaper = null }) {
                    Text("取消")
                }
            }
        )
    }
}

@Composable
private fun FilterChipPill(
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
            fontSize = 11.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp)
        )
    }
}
