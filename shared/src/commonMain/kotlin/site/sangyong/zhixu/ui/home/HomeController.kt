package site.sangyong.zhixu.ui.home

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.repository.ZhixuGateway

data class HomePaperItem(
    val paper: PaperDto,
    val categoryName: String,
    val isOffline: Boolean
)

data class HomeUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val activeSessions: List<ActiveSpeakerSession> = emptyList(),
    val continueReadingPaper: HomePaperItem? = null,
    val recentPapers: List<HomePaperItem> = emptyList(),
    val username: String = "",
    val baseUrl: String = "",
    val error: String? = null
)

class HomeController(
    private val repo: ZhixuGateway,
    private val scope: CoroutineScope,
    autoRefresh: Boolean = true,
    private val computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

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
            if (_uiState.value.continueReadingPaper != null || _uiState.value.recentPapers.isNotEmpty()) return@launch
            val username = runCatching { repo.currentUsername().orEmpty() }.getOrDefault("")
            val baseUrl = runCatching { repo.currentOrigin() }.getOrDefault("")
            val items = withContext(computeDispatcher) {
                val catMap = cached.categories.associate { it.id to it.name }
                cached.papers.sortedWith(
                    compareByDescending<PaperDto> { it.reading?.lastRead ?: 0.0 }
                        .thenByDescending { it.created }
                ).take(5).map { p ->
                    HomePaperItem(
                        paper = p,
                        categoryName = p.categoryId?.let { catMap[it] } ?: "未分类",
                        isOffline = runCatching { repo.isPaperOffline(p.id) }.getOrDefault(false)
                    )
                }
            }
            if (items.isNotEmpty() && _uiState.value.continueReadingPaper == null && _uiState.value.recentPapers.isEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    continueReadingPaper = items.firstOrNull(),
                    recentPapers = items,
                    username = username.ifBlank { _uiState.value.username },
                    baseUrl = baseUrl.ifBlank { _uiState.value.baseUrl }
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
            val cachedUsername = runCatching { repo.currentUsername().orEmpty() }.getOrDefault("")
            _uiState.value = _uiState.value.copy(
                isLoading = initial && _uiState.value.continueReadingPaper == null && _uiState.value.activeSessions.isEmpty(),
                isRefreshing = !initial,
                username = cachedUsername.ifBlank { _uiState.value.username },
                error = null
            )
            try {
                val baseUrl = repo.currentOrigin()
                val username = repo.currentUsername().orEmpty()
                val (sessions, overview) = coroutineScope {
                    val activeDef = async { runCatching { repo.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                    val readingDef = async { repo.getReadingOverview() }
                    activeDef.await() to readingDef.await()
                }
                val items = withContext(computeDispatcher) {
                    val catMap: Map<String, String> = overview.categories.associate { it.id to it.name }
                    val sortedPapers = overview.papers.sortedWith(
                        compareByDescending<PaperDto> { it.reading?.lastRead ?: 0.0 }
                            .thenByDescending { it.created }
                    )
                    sortedPapers.take(5).map { p ->
                        HomePaperItem(
                            paper = p,
                            categoryName = p.categoryId?.let { catMap[it] } ?: "未分类",
                            isOffline = repo.isPaperOffline(p.id)
                        )
                    }
                }

                lastRefreshSuccessMs = currentEpochMillis()
                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = false,
                    activeSessions = sessions,
                    continueReadingPaper = items.firstOrNull(),
                    recentPapers = items,
                    username = username,
                    baseUrl = baseUrl,
                    error = null
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = repo.formatError(t)
                )
            }
        }
    }
}
