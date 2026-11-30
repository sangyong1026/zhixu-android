package site.sangyong.zhixu.ios

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.data.repository.PreparedUploadFile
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

data class IosPresentationItem(
    val id: String,
    val kind: String, // "published" | "draft"
    val title: String,
    val topic: String,
    val date: String,
    val statusLabel: String,
    val previewUrl: String,
    val liveSession: ActiveSpeakerSession? = null
)

data class IosPresentationsState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val items: List<IosPresentationItem> = emptyList(),
    val error: String? = null
)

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
 */
class ZhixuIosBridge {
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val gateway = ZhixuIosGateway()
    val loginController = LoginController(repo = gateway, scope = mainScope)
    val homeController = HomeController(repo = gateway, scope = mainScope)
    val libraryController = LibraryController(repo = gateway, scope = mainScope)
    val accountController = AccountController(repo = gateway, scope = mainScope)
    val agentCoordinator = AgentSessionCoordinator(repo = gateway, scope = mainScope)

    private val _presentationsState = MutableStateFlow(IosPresentationsState())
    val presentationsState: StateFlow<IosPresentationsState> = _presentationsState.asStateFlow()

    fun checkSessionAsync(onResult: (Boolean) -> Unit) {
        mainScope.launch {
            val ok = runCatching { gateway.checkSession().authenticated }.getOrDefault(false)
            if (ok) {
                homeController.refresh(initial = true)
                libraryController.refresh(initial = true)
                accountController.refresh()
                refreshPresentations(initial = true)
            }
            onResult(ok)
        }
    }

    fun onLoggedInRefreshAll() {
        homeController.refresh(initial = true)
        libraryController.refresh(initial = true)
        accountController.refresh()
        refreshPresentations(initial = true)
        agentCoordinator.bootstrapIfNeeded(forceSessionRefresh = true)
    }

    fun refreshPresentations(initial: Boolean = false) {
        mainScope.launch {
            _presentationsState.value = _presentationsState.value.copy(
                isLoading = initial && _presentationsState.value.items.isEmpty(),
                isRefreshing = !initial,
                error = null
            )
            runCatching {
                val origin = gateway.currentOrigin()
                val activeDef = async { runCatching { gateway.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                val matsDef = async { gateway.getMaterials() }
                val studioDef = async { gateway.getStudioIfAllowed() }

                val sessions = activeDef.await()
                val mats = matsDef.await()
                val studio = studioDef.await()

                val sessionByTarget = sessions.associateBy { "${it.kind}:${it.target}" }
                val cards = mutableListOf<IosPresentationItem>()
                val seenMatIds = mutableSetOf<String>()

                studio?.items?.forEach { s ->
                    if (s.kind == "published") seenMatIds.add(s.id)
                    if (s.materialId.isNotEmpty()) seenMatIds.add(s.materialId)
                    val targetUrl = when {
                        !s.publishedUrl.isNullOrBlank() -> gateway.client.resolveUrl(s.publishedUrl)
                        s.kind == "draft" -> "$origin/api/editor/decks/${s.id}/preview"
                        else -> "$origin/materials/${s.id}/"
                    }
                    val status = when {
                        s.hasUnpublishedChanges -> "有未发布修改"
                        s.kind == "draft" -> "草稿"
                        else -> "已发布"
                    }
                    cards.add(
                        IosPresentationItem(
                            id = "${s.kind}:${s.id}",
                            kind = s.kind,
                            title = s.title.ifBlank { "未命名演示" },
                            topic = s.topic,
                            date = "",
                            statusLabel = status,
                            previewUrl = targetUrl,
                            liveSession = sessionByTarget["${s.kind}:${s.id}"]
                        )
                    )
                }

                mats.forEach { m ->
                    if (m.id in seenMatIds) return@forEach
                    val targetUrl = if (m.url.isNotBlank()) gateway.client.resolveUrl(m.url) else "$origin/materials/${m.id}/"
                    cards.add(
                        IosPresentationItem(
                            id = "published:${m.id}",
                            kind = "published",
                            title = m.title.ifBlank { "未命名演示" },
                            topic = m.topic,
                            date = m.date,
                            statusLabel = "已发布",
                            previewUrl = targetUrl,
                            liveSession = sessionByTarget["published:${m.id}"]
                        )
                    )
                }
                cards
            }.onSuccess { cards ->
                _presentationsState.value = IosPresentationsState(
                    isLoading = false,
                    isRefreshing = false,
                    items = cards,
                    error = null
                )
            }.onFailure { err ->
                _presentationsState.value = _presentationsState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = gateway.formatError(err)
                )
            }
        }
    }

    fun uploadAgentAttachmentFromPath(
        localPath: String,
        displayName: String,
        mimeType: String?
    ) {
        agentCoordinator.uploadAndAttachPrepared(
            itemCount = 1,
            startNewIfBusy = false,
            prepareAt = {
                PreparedUploadFile(
                    localPath = localPath,
                    displayName = displayName,
                    mimeType = mimeType
                )
            },
            cleanup = {}
        )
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

    fun observePresentationsState(onChange: (IosPresentationsState) -> Unit): CancellableStream =
        observeFlow(mainScope, presentationsState, onChange)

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
