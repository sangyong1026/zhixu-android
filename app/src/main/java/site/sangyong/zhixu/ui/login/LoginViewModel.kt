package site.sangyong.zhixu.ui.login

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.prefs.AppPreferences
import site.sangyong.zhixu.data.repository.ZhixuRepository

data class LoginUiState(
    val serverUrl: String = AppPreferences.DEFAULT_BASE_URL,
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
)

class LoginViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            val savedUrl = repo.prefs.getBaseUrl()
            val savedUser = repo.prefs.getUsername().orEmpty()
            _uiState.value = _uiState.value.copy(serverUrl = savedUrl, username = savedUser)
        }
    }

    fun updateServerUrl(url: String) {
        _uiState.value = _uiState.value.copy(serverUrl = url, error = null)
    }

    fun updateUsername(username: String) {
        _uiState.value = _uiState.value.copy(username = username, error = null)
    }

    fun updatePassword(password: String) {
        _uiState.value = _uiState.value.copy(password = password, error = null)
    }

    fun submitLogin(onSuccess: () -> Unit) {
        val current = _uiState.value
        if (current.serverUrl.isBlank()) {
            _uiState.value = current.copy(error = "请填写知序服务器地址。")
            return
        }
        if (current.username.isBlank() || current.password.isEmpty()) {
            _uiState.value = current.copy(error = "请输入账号和密码。")
            return
        }
        viewModelScope.launch {
            _uiState.value = current.copy(isLoading = true, error = null)
            runCatching {
                repo.login(current.serverUrl, current.username, current.password)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(isLoading = false, password = "", error = null)
                onSuccess()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = LoginViewModel(repo) as T
    }
}
