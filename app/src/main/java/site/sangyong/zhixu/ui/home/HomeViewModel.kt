package site.sangyong.zhixu.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import site.sangyong.zhixu.data.repository.ZhixuRepository

class HomeViewModel(
    repo: ZhixuRepository
) : ViewModel() {

    private val controller = HomeController(repo, viewModelScope)

    val uiState: StateFlow<HomeUiState> get() = controller.uiState

    fun refresh(initial: Boolean = false) = controller.refresh(initial)
    fun refreshIfStale(minIntervalMs: Long = 10_000L) = controller.refreshIfStale(minIntervalMs)

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(repo) as T
    }
}
