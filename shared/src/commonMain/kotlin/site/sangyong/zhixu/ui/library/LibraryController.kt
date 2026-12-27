package site.sangyong.zhixu.ui.library

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.repository.ZhixuGateway

enum class LibrarySortMode(val label: String) {
    RECENT_READ("最近阅读"),
    NEWEST("最新导入"),
    TITLE("标题 A–Z"),
    MOST_NOTES("批注最多")
}

data class LibraryPaperRow(
    val paper: PaperDto,
    val categoryName: String,
    val isOffline: Boolean
)

data class LibraryUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isMutating: Boolean = false,
    val categories: List<CategoryDto> = emptyList(),
    val allPapers: List<LibraryPaperRow> = emptyList(),
    val selectedCategoryId: String? = null, // null = 全部, "__uncategorized__" = 未分类
    val searchQuery: String = "",
    val onlyOffline: Boolean = false,
    val onlyBookmarked: Boolean = false,
    val sortMode: LibrarySortMode = LibrarySortMode.RECENT_READ,
    val downloadingPaperIds: Set<String> = emptySet(),
    val notice: String? = null,
    val error: String? = null
) {
    val filteredPapers: List<LibraryPaperRow>
        get() {
            val q = searchQuery.trim().lowercase()
            val matched = allPapers.filter { row ->
                val catMatch = when (selectedCategoryId) {
                    null -> true
                    "__uncategorized__" -> row.paper.categoryId == null
                    else -> row.paper.categoryId == selectedCategoryId
                }
                val offlineMatch = !onlyOffline || row.isOffline
                val bookmarkMatch = !onlyBookmarked || row.paper.bookmarked || row.paper.reading?.bookmarked == true
                val qMatch = q.isEmpty() ||
                    row.paper.title.lowercase().contains(q) ||
                    row.categoryName.lowercase().contains(q) ||
                    row.paper.sources.any { it.title.lowercase().contains(q) }
                catMatch && offlineMatch && bookmarkMatch && qMatch
            }
            return when (sortMode) {
                LibrarySortMode.RECENT_READ -> matched.sortedWith(
                    compareByDescending<LibraryPaperRow> { it.paper.reading?.lastRead ?: 0.0 }
                        .thenByDescending { it.paper.created }
                )
                LibrarySortMode.NEWEST -> matched.sortedByDescending { it.paper.created }
                LibrarySortMode.TITLE -> matched.sortedBy { it.paper.title.lowercase() }
                LibrarySortMode.MOST_NOTES -> matched.sortedWith(
                    compareByDescending<LibraryPaperRow> { it.paper.noteCount }
                        .thenByDescending { it.paper.reading?.lastRead ?: 0.0 }
                )
            }
        }
}

class LibraryController(
    private val repo: ZhixuGateway,
    private val scope: CoroutineScope,
    autoRefresh: Boolean = true,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val _uiState = MutableStateFlow(LibraryUiState())
    val uiState: StateFlow<LibraryUiState> = _uiState.asStateFlow()

    private var lastRefreshSuccessMs: Long = 0L

    init {
        if (autoRefresh) {
            hydrateFromCache()
            refresh(initial = true)
        }
    }

    private fun hydrateFromCache() {
        scope.launch {
            val cached = runCatching { repo.getCachedReadingOverview() }.getOrNull() ?: return@launch
            if (_uiState.value.allPapers.isNotEmpty()) return@launch
            val rows = withContext(computeDispatcher) {
                val catMap = cached.categories.associate { it.id to it.name }
                cached.papers
                    .sortedWith(compareByDescending<PaperDto> { it.reading?.lastRead ?: 0.0 }.thenByDescending { it.created })
                    .map { p ->
                        LibraryPaperRow(
                            paper = p,
                            categoryName = p.categoryId?.let { catMap[it] } ?: "未分类",
                            isOffline = runCatching { repo.isPaperOffline(p.id) }.getOrDefault(false)
                        )
                    }
            }
            if (rows.isNotEmpty() && _uiState.value.allPapers.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    categories = cached.categories,
                    allPapers = rows
                )
            }
        }
    }

    fun refreshIfStale(minIntervalMs: Long = 10_000L) {
        val now = currentEpochMillis()
        if (lastRefreshSuccessMs > 0L && (now - lastRefreshSuccessMs) < minIntervalMs) {
            return
        }
        refresh(initial = false)
    }

    fun refresh(initial: Boolean = false) {
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = initial && _uiState.value.allPapers.isEmpty(),
                isRefreshing = !initial,
                error = null
            )
            runCatching {
                val overview = repo.getReadingOverview()
                val rows = withContext(computeDispatcher) {
                    val catMap = overview.categories.associate { it.id to it.name }
                    overview.papers
                        .sortedWith(compareByDescending<PaperDto> { it.reading?.lastRead ?: 0.0 }.thenByDescending { it.created })
                        .map { p ->
                            LibraryPaperRow(
                                paper = p,
                                categoryName = p.categoryId?.let { catMap[it] } ?: "未分类",
                                isOffline = repo.isPaperOffline(p.id)
                            )
                        }
                }
                overview.categories to rows
            }.onSuccess { (cats, rows) ->
                lastRefreshSuccessMs = currentEpochMillis()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    categories = cats,
                    allPapers = rows,
                    error = null
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    fun selectCategory(categoryId: String?) {
        _uiState.value = _uiState.value.copy(selectedCategoryId = categoryId)
    }

    fun updateSearchQuery(query: String) {
        _uiState.value = _uiState.value.copy(searchQuery = query)
    }

    fun toggleOnlyOffline() {
        _uiState.value = _uiState.value.copy(onlyOffline = !_uiState.value.onlyOffline)
    }

    fun toggleOnlyBookmarked() {
        _uiState.value = _uiState.value.copy(onlyBookmarked = !_uiState.value.onlyBookmarked)
    }

    fun setSortMode(mode: LibrarySortMode) {
        _uiState.value = _uiState.value.copy(sortMode = mode)
    }

    fun clearAllFilters() {
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            selectedCategoryId = null,
            onlyOffline = false,
            onlyBookmarked = false
        )
    }

    fun toggleOffline(row: LibraryPaperRow) {
        val pid = row.paper.id
        if (pid in _uiState.value.downloadingPaperIds) return
        scope.launch {
            if (row.isOffline) {
                repo.removePaperOffline(pid)
                updateRowOfflineState(pid, false)
            } else {
                _uiState.value = _uiState.value.copy(downloadingPaperIds = _uiState.value.downloadingPaperIds + pid)
                runCatching {
                    repo.cachePaperOfflinePath(pid, row.paper.fileUrl)
                }.onSuccess {
                    updateRowOfflineState(pid, true)
                }.onFailure { err ->
                    _uiState.value = _uiState.value.copy(error = repo.formatError(err))
                }
                _uiState.value = _uiState.value.copy(downloadingPaperIds = _uiState.value.downloadingPaperIds - pid)
            }
        }
    }

    private fun updateRowOfflineState(pid: String, offline: Boolean) {
        val updated = _uiState.value.allPapers.map {
            if (it.paper.id == pid) it.copy(isOffline = offline) else it
        }
        _uiState.value = _uiState.value.copy(allPapers = updated)
    }

    fun clearNotice() {
        _uiState.value = _uiState.value.copy(notice = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun createCategory(name: String, onCreated: () -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _uiState.value = _uiState.value.copy(error = "请输入分类名称")
            return
        }
        if (trimmed.length > 40) {
            _uiState.value = _uiState.value.copy(error = "分类名称不能超过 40 个字符")
            return
        }
        if (trimmed == "未分类") {
            _uiState.value = _uiState.value.copy(error = "“未分类”为系统保留名称")
            return
        }
        if (_uiState.value.isMutating) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.createCategory(trimmed)
            }.onSuccess { created ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    categories = _uiState.value.categories + created,
                    notice = "已新建分类「${created.name}」"
                )
                refresh(initial = false)
                onCreated()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        if (_uiState.value.isMutating) return
        val targetName = _uiState.value.categories.firstOrNull { it.id == categoryId }?.name ?: "分类"
        scope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.deleteCategory(categoryId)
            }.onSuccess { res ->
                val nextSelected = if (_uiState.value.selectedCategoryId == categoryId) null else _uiState.value.selectedCategoryId
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    selectedCategoryId = nextSelected,
                    notice = if (res.papersMoved > 0) "已删除「$targetName」，${res.papersMoved} 篇论文已移至${res.destination}" else "已删除「$targetName」"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    fun moveCategory(categoryId: String, delta: Int) {
        if (_uiState.value.isMutating) return
        val currentCats = _uiState.value.categories
        val idx = currentCats.indexOfFirst { it.id == categoryId }
        val orderPair = computeSwappedCategoryOrder(currentCats.map { it.id }, idx, delta) ?: return
        val (previousIds, nextIds) = orderPair
        val catById = currentCats.associateBy { it.id }
        val reorderedCats = nextIds.mapNotNull { catById[it] }
        _uiState.value = _uiState.value.copy(categories = reorderedCats, isMutating = true, error = null)
        scope.launch {
            runCatching {
                repo.reorderCategories(ids = nextIds, previous = previousIds)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(isMutating = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
                refresh(initial = false)
            }
        }
    }

    fun recategorizePaper(paperId: String, categoryId: String?) {
        if (_uiState.value.isMutating) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.classifyPaper(paperId = paperId, categoryId = categoryId, title = null)
            }.onSuccess {
                val destName = categoryId?.let { cid ->
                    _uiState.value.categories.firstOrNull { it.id == cid }?.name
                } ?: "未分类"
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    notice = "已归类到「$destName」"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    fun renamePaper(paperId: String, currentCategoryId: String?, newTitle: String, onDone: () -> Unit = {}) {
        val trimmed = newTitle.trim()
        if (trimmed.isEmpty()) {
            _uiState.value = _uiState.value.copy(error = "论文标题不能为空")
            return
        }
        if (_uiState.value.isMutating) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.classifyPaper(paperId = paperId, categoryId = currentCategoryId, title = trimmed)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    notice = "已更新论文标题"
                )
                refresh(initial = false)
                onDone()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    fun deletePaper(paperId: String) {
        if (_uiState.value.isMutating) return
        val title = _uiState.value.allPapers.firstOrNull { it.paper.id == paperId }?.paper?.title ?: "论文"
        scope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.deletePaper(paperId)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    allPapers = _uiState.value.allPapers.filterNot { it.paper.id == paperId },
                    notice = "已从资料库删除「${title.take(20)}」"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.formatError(err)
                )
            }
        }
    }

    companion object {
        fun computeSwappedCategoryOrder(
            ids: List<String>,
            index: Int,
            delta: Int
        ): Pair<List<String>, List<String>>? {
            if (index !in ids.indices || delta == 0) return null
            val target = index + delta
            if (target !in ids.indices) return null
            val next = ids.toMutableList()
            val item = next[index]
            next[index] = next[target]
            next[target] = item
            return ids to next
        }
    }
}
