package site.sangyong.zhixu.ui.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.repository.ZhixuRepository

data class AccountUiState(
    val username: String = "",
    val role: String = "",
    val serverOrigin: String = ""
)

class AccountViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AccountUiState())
    val uiState: StateFlow<AccountUiState> = _uiState.asStateFlow()

    init {
        refresh()
    }

    fun refresh() {
        viewModelScope.launch {
            val origin = repo.currentOrigin()
            val user = repo.currentUsername().orEmpty()
            val role = repo.prefs.getRole().orEmpty()
            _uiState.value = AccountUiState(
                username = user,
                role = role,
                serverOrigin = origin
            )
        }
    }

    fun logout(onLoggedOut: () -> Unit) {
        viewModelScope.launch {
            repo.logout()
            onLoggedOut()
        }
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = AccountViewModel(repo) as T
    }
}
