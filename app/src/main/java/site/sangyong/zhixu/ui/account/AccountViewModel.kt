package site.sangyong.zhixu.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import site.sangyong.zhixu.data.repository.ZhixuRepository

class AccountViewModel(
    repo: ZhixuRepository
) : ViewModel() {

    private val controller = AccountController(repo, viewModelScope)

    val uiState: StateFlow<AccountUiState> get() = controller.uiState

    fun refresh() = controller.refresh()
    fun logout(onLoggedOut: () -> Unit) = controller.logout(onLoggedOut)

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountViewModel(repo) as T
    }
}
