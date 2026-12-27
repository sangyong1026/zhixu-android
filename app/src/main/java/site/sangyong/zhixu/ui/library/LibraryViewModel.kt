package site.sangyong.zhixu.ui.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import site.sangyong.zhixu.data.repository.ZhixuRepository

class LibraryViewModel(
    repo: ZhixuRepository
) : ViewModel() {

    private val controller = LibraryController(repo, viewModelScope)

    val uiState: StateFlow<LibraryUiState> get() = controller.uiState

    fun refresh(initial: Boolean = false) = controller.refresh(initial)
    fun refreshIfStale(minIntervalMs: Long = 10_000L) = controller.refreshIfStale(minIntervalMs)
    fun selectCategory(categoryId: String?) = controller.selectCategory(categoryId)
    fun updateSearchQuery(query: String) = controller.updateSearchQuery(query)
    fun toggleOnlyOffline() = controller.toggleOnlyOffline()
    fun toggleOnlyBookmarked() = controller.toggleOnlyBookmarked()
    fun setSortMode(mode: LibrarySortMode) = controller.setSortMode(mode)
    fun clearAllFilters() = controller.clearAllFilters()
    fun toggleOffline(row: LibraryPaperRow) = controller.toggleOffline(row)
    fun clearNotice() = controller.clearNotice()
    fun clearError() = controller.clearError()
    fun createCategory(name: String, onCreated: () -> Unit = {}) = controller.createCategory(name, onCreated)
    fun deleteCategory(categoryId: String) = controller.deleteCategory(categoryId)
    fun moveCategory(categoryId: String, delta: Int) = controller.moveCategory(categoryId, delta)
    fun recategorizePaper(paperId: String, categoryId: String?) = controller.recategorizePaper(paperId, categoryId)
    fun renamePaper(paperId: String, currentCategoryId: String?, newTitle: String, onDone: () -> Unit = {}) =
        controller.renamePaper(paperId, currentCategoryId, newTitle, onDone)
    fun deletePaper(paperId: String) = controller.deletePaper(paperId)

    companion object {
        fun computeSwappedCategoryOrder(
            ids: List<String>,
            index: Int,
            delta: Int
        ): Pair<List<String>, List<String>>? =
            LibraryController.computeSwappedCategoryOrder(ids, index, delta)
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LibraryViewModel(repo) as T
    }
}
