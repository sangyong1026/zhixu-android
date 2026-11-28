package site.sangyong.zhixu.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.repository.ZhixuRepository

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

class HomeViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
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
                val activeDef = async { runCatching { repo.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                val readingDef = async { repo.getReadingOverview() }

                val sessions = activeDef.await()
                val overview = readingDef.await()
                val catMap: Map<String, String> = overview.categories.associate { it.id to it.name }

                val sortedPapers = overview.papers.sortedWith(
                    compareByDescending<PaperDto> { it.reading?.lastRead ?: 0.0 }
                        .thenByDescending { it.created }
                )

                val items = sortedPapers.map { p ->
                    HomePaperItem(
                        paper = p,
                        categoryName = p.categoryId?.let { catMap[it] } ?: "未分类",
                        isOffline = repo.isPaperOffline(p.id)
                    )
                }

                _uiState.value = HomeUiState(
                    isLoading = false,
                    isRefreshing = false,
                    activeSessions = sessions,
                    continueReadingPaper = items.firstOrNull(),
                    recentPapers = items.take(5),
                    username = username,
                    baseUrl = baseUrl,
                    error = null
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = repo.network.formatThrowable(t)
                )
            }
        }
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(repo) as T
    }
}
