package site.sangyong.zhixu.ios

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.ui.account.AccountController
import site.sangyong.zhixu.ui.account.AccountUiState
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.agent.AgentUiState
import site.sangyong.zhixu.ui.home.HomeController
import site.sangyong.zhixu.ui.home.HomeUiState
import site.sangyong.zhixu.ui.library.LibraryController
import site.sangyong.zhixu.ui.library.LibraryUiState
import site.sangyong.zhixu.ui.login.LoginController
import site.sangyong.zhixu.ui.login.LoginUiState
import site.sangyong.zhixu.ui.speaker.SpeakerController
import site.sangyong.zhixu.ui.speaker.SpeakerState

class IosSpeakerSessionBridge(
    sid: String,
    gateway: ZhixuIosGateway
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val controller = SpeakerController(sid = sid, repo = gateway, scope = scope)

    fun observeState(onChange: (SpeakerState) -> Unit): CancellableStream =
        observeFlow(scope, controller.state, onChange)

    fun observeFontSp(onChange: (Float) -> Unit): CancellableStream =
        observeFlow(scope, controller.builtinFontSp, onChange)

    fun clear() {
        controller.clear()
    }
}

/**
 * Unified KMP bridge for SwiftUI (iOS 27 Liquid Glass shell).
 * Exposes all shared controllers, live StateFlow observers, and async helpers with zero Swift/Kotlin friction.
 */
class ZhixuIosBridge {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val gateway = ZhixuIosGateway()
    val loginController = LoginController(repo = gateway, scope = mainScope)
    val homeController = HomeController(repo = gateway, scope = mainScope)
    val libraryController = LibraryController(repo = gateway, scope = mainScope)
    val accountController = AccountController(repo = gateway, scope = mainScope)
    val agentCoordinator = AgentSessionCoordinator(repo = gateway, scope = mainScope)

    fun checkSessionAsync(onResult: (Boolean) -> Unit) {
        mainScope.launch {
            val ok = runCatching { gateway.checkSession().authenticated }.getOrDefault(false)
            if (ok) {
                homeController.refresh(initial = true)
                libraryController.refresh(initial = true)
                accountController.refresh()
            }
            onResult(ok)
        }
    }

    fun onLoggedInRefreshAll() {
        homeController.refresh(initial = true)
        libraryController.refresh(initial = true)
        accountController.refresh()
        agentCoordinator.bootstrapIfNeeded(forceSessionRefresh = true)
    }

    fun ensurePaperReadablePathAsync(
        paperId: String,
        fileUrl: String,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.ensurePaperReadablePath(paperId, fileUrl)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun setDarkTheme(enabled: Boolean) {
        gateway.setDarkTheme(enabled)
    }

    fun observeDarkTheme(onChange: (Boolean) -> Unit): CancellableStream =
        observeFlow(mainScope, gateway.darkThemeFlow, onChange)

    fun observeLoginState(onChange: (LoginUiState) -> Unit): CancellableStream =
        observeFlow(mainScope, loginController.uiState, onChange)

    fun observeHomeState(onChange: (HomeUiState) -> Unit): CancellableStream =
        observeFlow(mainScope, homeController.uiState, onChange)

    fun observeLibraryState(onChange: (LibraryUiState) -> Unit): CancellableStream =
        observeFlow(mainScope, libraryController.uiState, onChange)

    fun observeAccountState(onChange: (AccountUiState) -> Unit): CancellableStream =
        observeFlow(mainScope, accountController.uiState, onChange)

    fun observeAgentState(onChange: (AgentUiState) -> Unit): CancellableStream =
        observeFlow(mainScope, agentCoordinator.uiState, onChange)

    fun createSpeakerSessionBridge(sid: String): IosSpeakerSessionBridge =
        IosSpeakerSessionBridge(sid = sid, gateway = gateway)
}

private fun <T> observeFlow(
    scope: CoroutineScope,
    flow: StateFlow<T>,
    onChange: (T) -> Unit
): CancellableStream {
    val job = scope.launch {
        flow.collect { value ->
            onChange(value)
        }
    }
    return CancellableStream { job.cancel() }
}
