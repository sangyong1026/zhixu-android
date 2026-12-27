package site.sangyong.zhixu.ui.library

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.sign
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.composables.icons.lucide.ArrowDown
import com.composables.icons.lucide.ArrowUp
import com.composables.icons.lucide.ArrowUpDown
import com.composables.icons.lucide.BookmarkCheck
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.CircleAlert
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.FileCheck
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Pencil
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.Search
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Trash2
import com.composables.icons.lucide.X
import kotlinx.coroutines.delay
import site.sangyong.zhixu.core.theme.ZhixuColors
import site.sangyong.zhixu.core.theme.ZhixuSerif
import site.sangyong.zhixu.core.ui.ZhixuCard
import site.sangyong.zhixu.core.ui.ZhixuHairline
import site.sangyong.zhixu.core.ui.ZhixuIconButton
import site.sangyong.zhixu.core.ui.ZhixuLibrarySkeleton
import site.sangyong.zhixu.core.ui.ZhixuLightButton
import site.sangyong.zhixu.core.ui.ZhixuPrimaryButton
import site.sangyong.zhixu.core.ui.ZhixuReadingProgressBar
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.ui.common.ZhixuTopScrimFeatherHeight
import site.sangyong.zhixu.ui.common.ZhixuTopScrimHeader
import site.sangyong.zhixu.ui.home.PaperThumbnailBox

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LibraryScreen(
    viewModel: LibraryViewModel,
    baseUrl: String,
    scrollToTopNonce: Int = 0,
    bottomContentPadding: Dp = 0.dp,
    onExpandBottomBar: () -> Unit = {},
    onOpenPaper: (PaperDto) -> Unit,
    onPickLocalPdf: () -> Unit
) {
    val state by viewModel.uiState.collectAsState()
    val lifecycleOwner = LocalLifecycleOwner.current
    val listState = rememberLazyListState()
    val focusManager = LocalFocusManager.current
    val view = LocalView.current
    var sortMenuExpanded by remember { mutableStateOf(false) }
    var searchBarExpanded by remember { mutableStateOf(true) }
    val density = LocalDensity.current
    val collapseThresholdPx = with(density) { 48.dp.toPx() }
    val expandThresholdPx = with(density) { 24.dp.toPx() }
    val searchCollapseConnection = remember(collapseThresholdPx, expandThresholdPx) {
        var accum = 0f
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = -available.y
                if (dy == 0f) return Offset.Zero
                accum = if (sign(dy) == sign(accum)) accum + dy else dy
                if (searchBarExpanded && accum >= collapseThresholdPx) {
                    searchBarExpanded = false
                    accum = 0f
                } else if (!searchBarExpanded && accum <= -expandThresholdPx) {
                    searchBarExpanded = true
                    accum = 0f
                }
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(listState) {
        snapshotFlow {
            listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset <= 12
        }.collect { atTop ->
            if (atTop) {
                searchBarExpanded = true
                onExpandBottomBar()
            }
        }
    }
    val filtered = remember(
        state.allPapers,
        state.selectedCategoryId,
        state.searchQuery,
        state.onlyOffline,
        state.onlyBookmarked,
        state.sortMode
    ) {
        state.filteredPapers
    }
    val hasActiveFilter = state.searchQuery.isNotBlank() ||
        state.selectedCategoryId != null ||
        state.onlyOffline ||
        state.onlyBookmarked

    LaunchedEffect(state.notice) {
        if (state.notice != null) {
            delay(3200L)
            viewModel.clearNotice()
        }
    }

    LaunchedEffect(scrollToTopNonce) {
        if (scrollToTopNonce > 0) {
            listState.animateScrollToItem(0)
        }
    }
    LaunchedEffect(listState.isScrollInProgress) {
        if (listState.isScrollInProgress) {
            focusManager.clearFocus()
        }
    }
    var showCategoryManager by remember { mutableStateOf(false) }
    var newCategoryName by remember { mutableStateOf("") }
    var confirmDeleteCategory by remember { mutableStateOf<CategoryDto?>(null) }
    var actionPaper by remember { mutableStateOf<LibraryPaperRow?>(null) }
    var renameTarget by remember { mutableStateOf<LibraryPaperRow?>(null) }
    var renameInput by remember { mutableStateOf("") }
    var confirmDeletePaper by remember { mutableStateOf<LibraryPaperRow?>(null) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.refreshIfStale()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val statusBarTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val contentTopPadding = if (headerHeightPx > 0) {
        (with(density) { headerHeightPx.toDp() } - ZhixuTopScrimFeatherHeight).coerceAtLeast(statusBarTop)
    } else {
        statusBarTop + 146.dp
    }
    val pullRefreshState = rememberPullToRefreshState()

    val headerContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 10.dp, top = 8.dp, bottom = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("文献资料库", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = if (hasActiveFilter) "找到 ${filtered.size} / ${state.allPapers.size} 篇" else "${state.allPapers.size} 篇",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                val hasMenuFilterOrSort = state.onlyOffline ||
                    state.onlyBookmarked ||
                    state.sortMode != LibrarySortMode.RECENT_READ

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(end = 6.dp)
                ) {
                    Box {
                        Surface(
                            shape = CircleShape,
                            color = if (hasMenuFilterOrSort) ZhixuColors.RedWash else ZhixuColors.SheetWhite,
                            border = BorderStroke(
                                0.6.dp,
                                if (hasMenuFilterOrSort) ZhixuColors.RedWashBorder else ZhixuColors.Hairline
                            ),
                            shadowElevation = 0.dp,
                            modifier = Modifier
                                .size(34.dp)
                                .shadow(2.dp, CircleShape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    sortMenuExpanded = true
                                }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Lucide.ArrowUpDown,
                                    contentDescription = "筛选与排序",
                                    tint = if (hasMenuFilterOrSort) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = sortMenuExpanded,
                            onDismissRequest = { sortMenuExpanded = false },
                            containerColor = ZhixuColors.SheetWhite
                        ) {
                            Text(
                                text = "筛选",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Lucide.FileCheck,
                                        contentDescription = null,
                                        tint = if (state.onlyOffline) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "仅看离线",
                                        fontSize = 13.sp,
                                        fontWeight = if (state.onlyOffline) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (state.onlyOffline) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                    )
                                },
                                trailingIcon = if (state.onlyOffline) {
                                    {
                                        Icon(
                                            Lucide.Check,
                                            contentDescription = null,
                                            tint = ZhixuColors.CinnabarRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.toggleOnlyOffline()
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(
                                        Lucide.BookmarkCheck,
                                        contentDescription = null,
                                        tint = if (state.onlyBookmarked) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                },
                                text = {
                                    Text(
                                        text = "仅看收藏",
                                        fontSize = 13.sp,
                                        fontWeight = if (state.onlyBookmarked) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (state.onlyBookmarked) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                    )
                                },
                                trailingIcon = if (state.onlyBookmarked) {
                                    {
                                        Icon(
                                            Lucide.Check,
                                            contentDescription = null,
                                            tint = ZhixuColors.CinnabarRed,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                } else null,
                                onClick = {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.toggleOnlyBookmarked()
                                }
                            )
                            ZhixuHairline(modifier = Modifier.padding(vertical = 4.dp))
                            Text(
                                text = "排序",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ZhixuColors.InkMuted,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                            )
                            LibrarySortMode.entries.forEach { mode ->
                                val isSelected = state.sortMode == mode
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = mode.label,
                                            fontSize = 13.sp,
                                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                            color = if (isSelected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
                                        )
                                    },
                                    trailingIcon = if (isSelected) {
                                        {
                                            Icon(
                                                Lucide.Check,
                                                contentDescription = null,
                                                tint = ZhixuColors.CinnabarRed,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    } else null,
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        viewModel.setSortMode(mode)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                            if (hasMenuFilterOrSort) {
                                ZhixuHairline(modifier = Modifier.padding(vertical = 4.dp))
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "重置筛选与排序",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZhixuColors.CinnabarRed
                                        )
                                    },
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                        if (state.onlyOffline) viewModel.toggleOnlyOffline()
                                        if (state.onlyBookmarked) viewModel.toggleOnlyBookmarked()
                                        viewModel.setSortMode(LibrarySortMode.RECENT_READ)
                                        sortMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }

                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.SheetWhite,
                        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                        shadowElevation = 0.dp,
                        modifier = Modifier
                            .shadow(2.dp, CircleShape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
                            .clip(CircleShape)
                            .clickable(onClick = onPickLocalPdf)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(Lucide.Plus, contentDescription = null, modifier = Modifier.size(14.dp), tint = ZhixuColors.InkPrimary)
                            Text("导入 PDF", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkPrimary)
                        }
                    }
                }
            }

            // Floating Pure-White Rounded-xl Search Field (iOS-style collapse on scroll)
            androidx.compose.animation.AnimatedVisibility(
                visible = searchBarExpanded || state.searchQuery.isNotBlank(),
                enter = expandVertically(tween(200)) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
            ) {
            val searchShape = RoundedCornerShape(14.dp)
            Surface(
                shape = searchShape,
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                shadowElevation = 0.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(end = 6.dp)
                    .height(42.dp)
                    .shadow(2.dp, searchShape, ambientColor = ZhixuColors.ShadowAmbient, spotColor = ZhixuColors.ShadowSpot)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Lucide.Search, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(16.dp))
                    Box(
                        modifier = Modifier.weight(1f),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        if (state.searchQuery.isEmpty()) {
                            Text("搜索标题、分类或引用演示…", fontSize = 13.5.sp, color = ZhixuColors.InkSubtle)
                        }
                        BasicTextField(
                            value = state.searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 13.5.sp,
                                color = ZhixuColors.InkPrimary
                            ),
                            cursorBrush = SolidColor(ZhixuColors.CinnabarRed),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (state.searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(CircleShape)
                                .clickable { viewModel.updateSearchQuery("") },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Lucide.X, contentDescription = "清除搜索", tint = ZhixuColors.InkMuted, modifier = Modifier.size(15.dp))
                        }
                    }
                }
            }
            }

            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = PaddingValues(end = 6.dp)
            ) {
                item {
                    CategoryChip(
                        label = "全部 ${state.allPapers.size}",
                        selected = state.selectedCategoryId == null,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.selectCategory(null)
                        }
                    )
                }
                items(state.categories, key = { it.id }) { cat ->
                    CategoryChip(
                        label = cat.name,
                        selected = state.selectedCategoryId == cat.id,
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.selectCategory(cat.id)
                        }
                    )
                }
                item {
                    CategoryChip(
                        label = "未分类",
                        selected = state.selectedCategoryId == "__uncategorized__",
                        onClick = {
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            viewModel.selectCategory("__uncategorized__")
                        }
                    )
                }
                item {
                    Surface(
                        shape = CircleShape,
                        color = ZhixuColors.SheetWhite,
                        border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                        modifier = Modifier
                            .clip(CircleShape)
                            .clickable { showCategoryManager = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Lucide.SlidersHorizontal, contentDescription = null, tint = ZhixuColors.InkMuted, modifier = Modifier.size(12.dp))
                            Text("管理分类", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = ZhixuColors.InkPrimary)
                        }
                    }
                }
            }

            // Active filter/sort chips (0dp height in default state)
            if (state.onlyOffline || state.onlyBookmarked || state.sortMode != LibrarySortMode.RECENT_READ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(end = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (state.onlyOffline) {
                        Surface(
                            shape = CircleShape,
                            color = ZhixuColors.RedWash,
                            border = BorderStroke(0.6.dp, ZhixuColors.RedWashBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.toggleOnlyOffline()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("仅离线", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.CinnabarRed)
                                Icon(Lucide.X, contentDescription = "移除仅离线筛选", tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                    if (state.onlyBookmarked) {
                        Surface(
                            shape = CircleShape,
                            color = ZhixuColors.RedWash,
                            border = BorderStroke(0.6.dp, ZhixuColors.RedWashBorder),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.toggleOnlyBookmarked()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("仅收藏", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.CinnabarRed)
                                Icon(Lucide.X, contentDescription = "移除仅收藏筛选", tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                    if (state.sortMode != LibrarySortMode.RECENT_READ) {
                        Surface(
                            shape = CircleShape,
                            color = ZhixuColors.SheetWhite,
                            border = BorderStroke(0.6.dp, ZhixuColors.Hairline),
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable {
                                    view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                    viewModel.setSortMode(LibrarySortMode.RECENT_READ)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text("排序：${state.sortMode.label}", fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkPrimary)
                                Icon(Lucide.X, contentDescription = "恢复默认排序", tint = ZhixuColors.InkMuted, modifier = Modifier.size(11.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ZhixuColors.PaperBg)
    ) {
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(initial = false) },
            state = pullRefreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = pullRefreshState,
                    isRefreshing = state.isRefreshing,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .padding(top = contentTopPadding),
                    containerColor = ZhixuColors.SheetWhite,
                    color = ZhixuColors.CinnabarRed
                )
            },
            modifier = Modifier
                .fillMaxSize()
                .nestedScroll(searchCollapseConnection)
        ) {
            if (state.isLoading) {
                ZhixuLibrarySkeleton(modifier = Modifier.fillMaxSize().padding(top = contentTopPadding))
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, top = contentTopPadding + 10.dp, end = 16.dp, bottom = 16.dp + bottomContentPadding),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (state.notice != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.LiveGreenWash,
                                border = BorderStroke(0.8.dp, ZhixuColors.LiveGreenBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(state.notice!!, color = ZhixuColors.LiveGreen, fontSize = 12.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                    Icon(
                                        Lucide.X,
                                        contentDescription = "关闭提示",
                                        tint = ZhixuColors.LiveGreen,
                                        modifier = Modifier.size(15.dp).clickable { viewModel.clearNotice() }
                                    )
                                }
                            }
                        }
                    }

                    if (state.error != null) {
                        item {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.RedWash,
                                border = BorderStroke(1.dp, ZhixuColors.NoticeBorder)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Lucide.CircleAlert, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(16.dp))
                                        Text(state.error!!, color = ZhixuColors.CinnabarRed, fontSize = 12.sp)
                                    }
                                    Icon(
                                        Lucide.X,
                                        contentDescription = "关闭",
                                        tint = ZhixuColors.CinnabarRed,
                                        modifier = Modifier.size(15.dp).clickable { viewModel.clearError() }
                                    )
                                }
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            ZhixuCard {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("没有匹配的论文", style = MaterialTheme.typography.titleSmall)
                                    Text("尝试切换分类筛选，或点击右上角「导入 PDF」从本机/微信添加论文。", style = MaterialTheme.typography.bodySmall)
                                    if (hasActiveFilter) {
                                        ZhixuLightButton(
                                            onClick = { viewModel.clearAllFilters() },
                                            activeTint = true,
                                            chromeHeight = 32.dp
                                        ) {
                                            Text("清除筛选", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        items(filtered, key = { it.paper.id }, contentType = { "paper_row" }) { row ->
                            val isBusy = row.paper.id in state.downloadingPaperIds
                            val page = row.paper.reading?.page ?: 1
                            ZhixuCard(
                                onClick = { onOpenPaper(row.paper) },
                                onLongClick = { actionPaper = row }
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    PaperThumbnailBox(
                                        thumbnailUrl = baseUrl + row.paper.thumbnailUrl,
                                        pages = row.paper.pages,
                                        widthDp = 54
                                    )
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.Top
                                        ) {
                                            Text(
                                                text = row.paper.title,
                                                fontFamily = ZhixuSerif,
                                                fontSize = 15.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                lineHeight = 22.sp,
                                                color = ZhixuColors.InkPrimary,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (row.paper.bookmarked || row.paper.reading?.bookmarked == true) {
                                                Icon(
                                                    imageVector = Lucide.BookmarkCheck,
                                                    contentDescription = "已收藏",
                                                    tint = ZhixuColors.CinnabarRed,
                                                    modifier = Modifier.padding(start = 6.dp, top = 2.dp).size(16.dp)
                                                )
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = buildString {
                                                    append("${row.categoryName} · 第 $page/${row.paper.pages} 页")
                                                    if (row.paper.noteCount > 0) {
                                                        append(" · ${row.paper.noteCount} 条批注")
                                                    }
                                                },
                                                fontSize = 12.sp,
                                                color = ZhixuColors.InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (row.paper.pages > 1 && row.paper.reading != null && page >= row.paper.pages) {
                                                Text(
                                                    text = "· 已读完",
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = ZhixuColors.LiveGreen,
                                                    maxLines = 1
                                                )
                                            }
                                        }
                                        if (row.paper.pages > 1 && row.paper.reading != null) {
                                            val prog = (page.toFloat() / row.paper.pages).coerceIn(0f, 1f)
                                            ZhixuReadingProgressBar(
                                                progress = prog,
                                                height = 2.5.dp,
                                                fillColor = if (page >= row.paper.pages) ZhixuColors.LiveGreen else ZhixuColors.CinnabarRed,
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        if (row.paper.sources.isNotEmpty()) {
                                            Text(
                                                text = "引用汇报：${row.paper.sources.first().title}",
                                                fontSize = 11.5.sp,
                                                color = ZhixuColors.InkMuted,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }

                                    // Lightweight borderless offline toggle icon (48dp touch area)
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(CircleShape)
                                            .clickable(enabled = !isBusy) {
                                                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                                                viewModel.toggleOffline(row)
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = ZhixuColors.CinnabarRed
                                            )
                                        } else {
                                            Icon(
                                                imageVector = if (row.isOffline) Lucide.FileCheck else Lucide.Download,
                                                contentDescription = if (row.isOffline) "已离线，点击取消缓存" else "点击缓存离线",
                                                tint = if (row.isOffline) ZhixuColors.LiveGreen else ZhixuColors.InkSubtle,
                                                modifier = Modifier.size(20.dp)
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

        ZhixuTopScrimHeader(
            onMeasuredHeightPx = { headerHeightPx = it },
            modifier = Modifier.align(Alignment.TopCenter)
        ) {
            headerContent()
        }
    }

    // Category Management Sheet (Create / Reorder / Delete)
    if (showCategoryManager) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showCategoryManager = false },
            sheetState = sheetState,
            containerColor = ZhixuColors.PaperBg
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 26.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("管理论文分类", style = MaterialTheme.typography.titleMedium)
                    Text("${state.categories.size} 个分类", style = MaterialTheme.typography.bodySmall)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = newCategoryName,
                        onValueChange = { newCategoryName = it },
                        placeholder = { Text("输入新分类名称…", fontSize = 13.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(12.dp),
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
                    ZhixuPrimaryButton(
                        onClick = {
                            viewModel.createCategory(newCategoryName) { newCategoryName = "" }
                        },
                        enabled = !state.isMutating && newCategoryName.isNotBlank(),
                        chromeHeight = 46.dp
                    ) {
                        Text("新建", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (state.categories.isEmpty()) {
                    Text(
                        text = "暂无自定义分类，可在上方输入名称新建。",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(state.categories, key = { _, cat -> cat.id }) { idx, cat ->
                            val count = state.allPapers.count { it.paper.categoryId == cat.id }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ZhixuColors.SheetWhite,
                                border = BorderStroke(0.7.dp, ZhixuColors.Hairline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = cat.name,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ZhixuColors.InkPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$count 篇论文",
                                            fontSize = 11.5.sp,
                                            color = ZhixuColors.InkMuted
                                        )
                                    }
                                    ZhixuIconButton(
                                        icon = Lucide.ArrowUp,
                                        contentDescription = "上移分类",
                                        enabled = !state.isMutating && idx > 0,
                                        tint = ZhixuColors.InkPrimary,
                                        onClick = { viewModel.moveCategory(cat.id, -1) }
                                    )
                                    ZhixuIconButton(
                                        icon = Lucide.ArrowDown,
                                        contentDescription = "下移分类",
                                        enabled = !state.isMutating && idx < state.categories.lastIndex,
                                        tint = ZhixuColors.InkPrimary,
                                        onClick = { viewModel.moveCategory(cat.id, +1) }
                                    )
                                    ZhixuIconButton(
                                        icon = Lucide.Trash2,
                                        contentDescription = "删除分类",
                                        enabled = !state.isMutating,
                                        tint = ZhixuColors.CinnabarRed,
                                        onClick = { confirmDeleteCategory = cat }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Confirm Delete Category
    confirmDeleteCategory?.let { cat ->
        val count = state.allPapers.count { it.paper.categoryId == cat.id }
        AlertDialog(
            onDismissRequest = { confirmDeleteCategory = null },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("删除分类「${cat.name}」？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = if (count > 0) "删除后，该分类下的 $count 篇论文会自动移至「未分类」，不会删除论文文件或批注。" else "确定要删除这个空分类吗？",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeleteCategory = null
                        viewModel.deleteCategory(cat.id)
                    }
                ) {
                    Text("确认删除", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteCategory = null }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }

    // Long-Press Paper Action Popup Dialog
    actionPaper?.let { row ->
        Dialog(onDismissRequest = { actionPaper = null }) {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = ZhixuColors.SheetWhite,
                border = BorderStroke(0.8.dp, ZhixuColors.Hairline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = row.paper.title,
                            fontFamily = ZhixuSerif,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ZhixuColors.InkPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${row.categoryName} · 共 ${row.paper.pages} 页",
                            fontSize = 12.sp,
                            color = ZhixuColors.InkMuted
                        )
                    }

                    ZhixuHairline()

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("移动到分类", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = ZhixuColors.InkMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            val currentCid = row.paper.categoryId
                            CategoryPickChip(
                                label = "未分类",
                                selected = currentCid == null,
                                onClick = {
                                    actionPaper = null
                                    if (currentCid != null) viewModel.recategorizePaper(row.paper.id, null)
                                }
                            )
                            state.categories.forEach { cat ->
                                CategoryPickChip(
                                    label = cat.name,
                                    selected = currentCid == cat.id,
                                    onClick = {
                                        actionPaper = null
                                        if (currentCid != cat.id) viewModel.recategorizePaper(row.paper.id, cat.id)
                                    }
                                )
                            }
                        }
                    }

                    ZhixuHairline()

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        PopupMenuRow(
                            icon = Lucide.Pencil,
                            label = "重命名论文",
                            onClick = {
                                actionPaper = null
                                renameInput = row.paper.title
                                renameTarget = row
                            }
                        )
                        PopupMenuRow(
                            icon = if (row.isOffline) Lucide.FileCheck else Lucide.Download,
                            label = if (row.isOffline) "取消离线缓存" else "缓存论文离线阅读",
                            tint = if (row.isOffline) ZhixuColors.LiveGreen else ZhixuColors.InkPrimary,
                            onClick = {
                                actionPaper = null
                                viewModel.toggleOffline(row)
                            }
                        )
                        PopupMenuRow(
                            icon = Lucide.Trash2,
                            label = "从资料库删除",
                            tint = ZhixuColors.CinnabarRed,
                            onClick = {
                                actionPaper = null
                                confirmDeletePaper = row
                            }
                        )
                    }
                }
            }
        }
    }

    // Rename Paper Dialog
    renameTarget?.let { row ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("重命名论文", style = MaterialTheme.typography.titleMedium) },
            text = {
                OutlinedTextField(
                    value = renameInput,
                    onValueChange = { renameInput = it },
                    singleLine = true,
                    label = { Text("论文标题") },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = ZhixuColors.CinnabarRed,
                        unfocusedBorderColor = ZhixuColors.ButtonBorder,
                        focusedContainerColor = ZhixuColors.SheetWhite,
                        unfocusedContainerColor = ZhixuColors.SheetWhite,
                        focusedTextColor = ZhixuColors.InkPrimary,
                        unfocusedTextColor = ZhixuColors.InkPrimary,
                        cursorColor = ZhixuColors.CinnabarRed
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(
                    enabled = renameInput.isNotBlank() && !state.isMutating,
                    onClick = {
                        val target = row
                        renameTarget = null
                        viewModel.renamePaper(target.paper.id, target.paper.categoryId, renameInput)
                    }
                ) {
                    Text("保存", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }

    // Confirm Delete Paper
    confirmDeletePaper?.let { row ->
        AlertDialog(
            onDismissRequest = { confirmDeletePaper = null },
            containerColor = ZhixuColors.SheetWhite,
            title = { Text("删除论文？", style = MaterialTheme.typography.titleMedium) },
            text = {
                Text(
                    text = "确定从文献资料库移除《${row.paper.title}》吗？本机离线缓存也会同步清理；若已有演示文稿引用该论文，原稿中的引用快照将保留。",
                    fontSize = 13.5.sp,
                    color = ZhixuColors.InkPrimary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDeletePaper = null
                        viewModel.deletePaper(row.paper.id)
                    }
                ) {
                    Text("确认删除", color = ZhixuColors.CinnabarRed, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeletePaper = null }) {
                    Text("取消", color = ZhixuColors.InkMuted)
                }
            }
        )
    }
}

@Composable
private fun CategoryPickChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
        border = BorderStroke(0.6.dp, if (selected) ZhixuColors.RedWashBorder else ZhixuColors.Hairline),
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (selected) {
                Icon(Lucide.Check, contentDescription = null, tint = ZhixuColors.CinnabarRed, modifier = Modifier.size(12.dp))
            }
            Text(
                text = label,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkPrimary
            )
        }
    }
}

@Composable
private fun PopupMenuRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    tint: Color = ZhixuColors.InkPrimary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(label, fontSize = 14.sp, fontWeight = FontWeight.Medium, color = tint)
    }
}

@Composable
private fun CategoryChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) ZhixuColors.RedWash else ZhixuColors.PanelBg,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) ZhixuColors.CinnabarRed else ZhixuColors.InkMuted,
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
        )
    }
}
