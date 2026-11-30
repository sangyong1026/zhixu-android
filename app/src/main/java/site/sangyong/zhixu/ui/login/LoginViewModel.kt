package site.sangyong.zhixu.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import site.sangyong.zhixu.data.repository.ZhixuRepository

class LoginViewModel(
    repo: ZhixuRepository
) : ViewModel() {

    private val controller = LoginController(repo, viewModelScope)

    val uiState: StateFlow<LoginUiState> get() = controller.uiState

    fun updateServerUrl(url: String) = controller.updateServerUrl(url)
    fun updateUsername(username: String) = controller.updateUsername(username)
    fun updatePassword(password: String) = controller.updatePassword(password)
    fun submitLogin(onSuccess: () -> Unit) = controller.submitLogin(onSuccess)

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LoginViewModel(repo) as T
    }
}
