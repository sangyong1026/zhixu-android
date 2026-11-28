package site.sangyong.zhixu.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import site.sangyong.zhixu.BuildConfig
import site.sangyong.zhixu.core.push.PushRegistrationStatus
import site.sangyong.zhixu.core.push.PushSyncManager
import site.sangyong.zhixu.core.update.UpdateCheckLogic
import site.sangyong.zhixu.data.cache.CacheStorageStats
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.prefs.DeckPreviewMode
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import site.sangyong.zhixu.data.prefs.PdfRenderQuality
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File

data class SettingsMetaState(
    val username: String = "",
    val serverOrigin: String = "",
    val stats: CacheStorageStats = CacheStorageStats(0, 0, 0, 0, 0, 0),
    val dismissedUnmappedCount: Int = 0,
    val feedbackMessage: String? = null
)

sealed interface AppUpdateState {
    data object Idle : AppUpdateState
    data object Checking : AppUpdateState
    data object UpToDate : AppUpdateState
    data class UpdateAvailable(val release: AndroidReleaseDto) : AppUpdateState
    data class Downloading(
        val release: AndroidReleaseDto,
        val downloadedBytes: Long,
        val totalBytes: Long
    ) : AppUpdateState
    data class ReadyToInstall(val release: AndroidReleaseDto, val apkPath: String) : AppUpdateState
    data class Error(val message: String) : AppUpdateState
}

class SettingsViewModel(
    private val repo: ZhixuRepository,
    private val pushSyncManager: PushSyncManager? = null
) : ViewModel() {

    val settings: StateFlow<AppSettings> = repo.prefs.appSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppSettings()
    )

    val pushStatus: StateFlow<PushRegistrationStatus> =
        pushSyncManager?.status ?: MutableStateFlow(PushRegistrationStatus())

    private val _meta = MutableStateFlow(SettingsMetaState())
    val meta: StateFlow<SettingsMetaState> = _meta.asStateFlow()

    private val _updateState = MutableStateFlow<AppUpdateState>(AppUpdateState.Idle)
    val updateState: StateFlow<AppUpdateState> = _updateState.asStateFlow()

    init {
        refreshMeta()
    }

    fun refreshMeta() {
        viewModelScope.launch {
            val origin = repo.currentOrigin()
            val user = repo.currentUsername().orEmpty()
            val stats = repo.getStorageStats()
            val dismissedCnt = repo.prefs.getDismissedUnmappedIds().size
            _meta.value = _meta.value.copy(
                username = user,
                serverOrigin = origin,
                stats = stats,
                dismissedUnmappedCount = dismissedCnt
            )
        }
    }

    fun applyDiscoveredUpdate(release: AndroidReleaseDto) {
        if (_updateState.value is AppUpdateState.Idle &&
            UpdateCheckLogic.isUpdateAvailable(BuildConfig.VERSION_CODE, release)
        ) {
            _updateState.value = AppUpdateState.UpdateAvailable(release)
        }
    }

    fun checkForUpdate() {
        if (_updateState.value is AppUpdateState.Checking || _updateState.value is AppUpdateState.Downloading) return
        viewModelScope.launch {
            _updateState.value = AppUpdateState.Checking
            runCatching {
                repo.checkAndroidUpdate()
            }.onSuccess { remote ->
                if (UpdateCheckLogic.isUpdateAvailable(BuildConfig.VERSION_CODE, remote)) {
                    _updateState.value = AppUpdateState.UpdateAvailable(remote)
                } else {
                    _updateState.value = AppUpdateState.UpToDate
                }
            }.onFailure { err ->
                _updateState.value = AppUpdateState.Error(repo.network.formatThrowable(err))
            }
        }
    }

    fun downloadUpdate(
        release: AndroidReleaseDto,
        onReadyToInstall: (File) -> Unit
    ) {
        if (_updateState.value is AppUpdateState.Downloading) return
        viewModelScope.launch {
            _updateState.value = AppUpdateState.Downloading(release, 0L, release.sizeBytes)
            runCatching {
                repo.downloadAndroidUpdate(release) { downloaded, total ->
                    val resolvedTotal = if (total > 0L) total else release.sizeBytes
                    _updateState.value = AppUpdateState.Downloading(release, downloaded, resolvedTotal)
                }
            }.onSuccess { apkFile ->
                _updateState.value = AppUpdateState.ReadyToInstall(release, apkFile.absolutePath)
                onReadyToInstall(apkFile)
            }.onFailure { err ->
                _updateState.value = AppUpdateState.Error(repo.network.formatThrowable(err))
            }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repo.prefs.setThemeMode(mode) }
    }

    fun setPdfColorFilterMode(mode: PdfColorFilterMode) {
        viewModelScope.launch { repo.prefs.setPdfColorFilterMode(mode) }
    }

    fun setPdfPagingMode(mode: PdfPagingMode) {
        viewModelScope.launch { repo.prefs.setPdfPagingMode(mode) }
    }

    fun setPdfRenderQuality(quality: PdfRenderQuality) {
        viewModelScope.launch { repo.prefs.setPdfRenderQuality(quality) }
    }

    fun setDefaultHighlightColor(color: String) {
        viewModelScope.launch { repo.prefs.setDefaultHighlightColor(color) }
    }

    fun setDeckPreviewMode(mode: DeckPreviewMode) {
        viewModelScope.launch { repo.prefs.setDeckPreviewMode(mode) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { repo.prefs.setKeepScreenOn(enabled) }
    }

    fun setSpeakerAutoCollapse(enabled: Boolean) {
        viewModelScope.launch { repo.prefs.setSpeakerAutoCollapse(enabled) }
    }

    fun adjustBuiltinFont(deltaSp: Float) {
        viewModelScope.launch {
            repo.prefs.setBuiltinFontSp(settings.value.builtinFontSp + deltaSp)
        }
    }

    fun setDefaultCacheOfflineOnImport(enabled: Boolean) {
        viewModelScope.launch { repo.prefs.setDefaultCacheOfflineOnImport(enabled) }
    }

    fun setNotifyAgentResult(enabled: Boolean) {
        viewModelScope.launch {
            repo.prefs.setNotifyAgentResult(enabled)
            pushSyncManager?.syncRegistrationIfAuthenticated()
        }
    }

    fun setNotifySpeakerLive(enabled: Boolean) {
        viewModelScope.launch {
            repo.prefs.setNotifySpeakerLive(enabled)
            pushSyncManager?.syncRegistrationIfAuthenticated()
        }
    }

    fun refreshPushSync() {
        pushSyncManager?.syncRegistrationIfAuthenticated()
    }

    fun sendTestNotification() {
        val ok = pushSyncManager?.sendTestNotification() ?: false
        _meta.value = _meta.value.copy(
            feedbackMessage = if (ok) {
                "已发送测试通知；若未看到顶部横幅，请点「系统通知设置」开启悬浮通知"
            } else {
                "系统通知权限未开启，请先点上方「去开启」或系统通知设置"
            }
        )
    }

    fun resetDismissedUnmappedNotices() {
        viewModelScope.launch {
            repo.prefs.clearDismissedUnmappedIds()
            _meta.value = _meta.value.copy(
                dismissedUnmappedCount = 0,
                feedbackMessage = "已恢复所有讲稿的「未关联页码」提示"
            )
        }
    }

    fun clearFeedback() {
        _meta.value = _meta.value.copy(feedbackMessage = null)
    }

    class Factory(
        private val repo: ZhixuRepository,
        private val pushSyncManager: PushSyncManager? = null
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            SettingsViewModel(repo, pushSyncManager) as T
    }
}
