package site.sangyong.zhixu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.cache.CacheStorageStats
import site.sangyong.zhixu.data.cache.CachedFileItem
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import site.sangyong.zhixu.data.repository.ZhixuRepository

data class StorageUiState(
    val stats: CacheStorageStats = CacheStorageStats(0, 0L, 0, 0L, 0, 0L),
    val cachedFiles: List<CachedFileItem> = emptyList(),
    val isLoading: Boolean = true,
    val isDeleting: Boolean = false,
    val feedbackMessage: String? = null
)

class StorageViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(StorageUiState())
    val uiState: StateFlow<StorageUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = _uiState.value.cachedFiles.isEmpty())
            val stats = repo.getStorageStats()
            val files = runCatching { repo.listCachedFiles() }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                stats = stats,
                cachedFiles = files,
                isLoading = false
            )
        }
    }

    fun deleteSelected(paths: Set<String>) {
        if (paths.isEmpty() || _uiState.value.isDeleting) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isDeleting = true)
            val (count, freed) = runCatching { repo.deleteCachedFiles(paths) }.getOrDefault(0 to 0L)
            val stats = repo.getStorageStats()
            val files = runCatching { repo.listCachedFiles() }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                stats = stats,
                cachedFiles = files,
                isDeleting = false,
                feedbackMessage = "已清理 $count 项缓存，释放 ${OfflineCacheManager.formatBytes(freed)}"
            )
        }
    }

    fun clearAll() {
        if (_uiState.value.isDeleting) return
        viewModelScope.launch {
            val prevBytes = _uiState.value.stats.totalBytes
            _uiState.value = _uiState.value.copy(isDeleting = true)
            runCatching { repo.clearAllAccountCache() }
            val stats = repo.getStorageStats()
            val files = runCatching { repo.listCachedFiles() }.getOrDefault(emptyList())
            _uiState.value = _uiState.value.copy(
                stats = stats,
                cachedFiles = files,
                isDeleting = false,
                feedbackMessage = "已清空全部本地缓存（释放 ${OfflineCacheManager.formatBytes(prevBytes)}）"
            )
        }
    }

    fun clearFeedback() {
        _uiState.value = _uiState.value.copy(feedbackMessage = null)
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = StorageViewModel(repo) as T
    }
}
