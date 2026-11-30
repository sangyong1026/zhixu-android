package site.sangyong.zhixu.ui.account

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.repository.ZhixuGateway

data class AccountUiState(
    val username: String = "",
    val role: String = "",
    val serverOrigin: String = ""
)

class AccountController(
    private val repo: ZhixuGateway,
    private val scope: CoroutineScope
) {
    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        scope.launch {
            val origin = repo.currentOrigin()
            val user = repo.currentUsername().orEmpty()
            val role = repo.getSavedRole().orEmpty()
            _uiState.value = AccountUiState(
                username = user,
                role = role,
                serverOrigin = origin
            )
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        scope.launch {
            repo.logout()
            onLoggedOut()
        }
    }
}
