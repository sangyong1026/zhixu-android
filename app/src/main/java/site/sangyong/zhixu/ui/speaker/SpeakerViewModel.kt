package site.sangyong.zhixu.ui.speaker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.StateFlow
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.repository.ZhixuRepository

class SpeakerViewModel(
    sid: String,
    repo: ZhixuRepository
) : ViewModel() {

    private val controller = SpeakerController(sid, repo, viewModelScope)

    val state: StateFlow<SpeakerState> get() = controller.state
    val builtinFontSp: StateFlow<Float> get() = controller.builtinFontSp
    val appSettings: StateFlow<AppSettings> get() = controller.appSettings

    fun startPolling() = controller.startPolling()
    fun stopPolling() = controller.stopPolling()
    fun forcePollNow() = controller.forcePollNow()
    fun retryLoadSource() = controller.retryLoadSource()
    fun movePage(delta: Int) = controller.movePage(delta)
    fun onPdfPageScrolled(page1Based: Int, totalPdfPages: Int? = null) =
        controller.onPdfPageScrolled(page1Based, totalPdfPages)
    fun selectSource(sourceId: String) = controller.selectSource(sourceId)
    fun toggleIndependentReading() = controller.toggleIndependentReading()
    fun resumeFollowingDesktop() = controller.resumeFollowingDesktop()
    fun dismissUnmappedNotice() = controller.dismissUnmappedNotice()
    fun adjustBuiltinFont(deltaSp: Float) = controller.adjustBuiltinFont(deltaSp)

    override fun onCleared() {
        super.onCleared()
        controller.clear()
    }

    class Factory(
        private val sid: String,
        private val repo: ZhixuRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = SpeakerViewModel(sid, repo) as T
    }
}
