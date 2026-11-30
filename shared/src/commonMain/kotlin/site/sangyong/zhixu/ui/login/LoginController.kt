package site.sangyong.zhixu.ui.login

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.repository.ZHIXU_DEFAULT_BASE_URL
import site.sangyong.zhixu.data.repository.ZhixuGateway

data class LoginUiState(
    val serverUrl: String = ZHIXU_DEFAULT_BASE_URL,
    val username: String = "",
    val password: String = "",
    val isLoading: Boolean = false,
    val error: String? = null
)

class LoginController(
    private val repo: ZhixuGateway,
    private val scope: CoroutineScope
) {
    private val _uiState = MutableStateFlow(LoginUiState())
    val uiState: StateFlow<LoginUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            val savedUrl = repo.getSavedBaseUrl()
            val savedUser = repo.getSavedUsername().orEmpty()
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
        scope.launch {
            _uiState.value = current.copy(isLoading = true, error = null)
            runCatching {
                repo.login(current.serverUrl, current.username, current.password)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(isLoading = false, password = "", error = null)
                onSuccess()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = repo.formatError(err)
                )
            }
        }
    }
}
