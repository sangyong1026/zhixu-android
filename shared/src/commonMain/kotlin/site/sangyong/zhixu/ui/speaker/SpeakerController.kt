package site.sangyong.zhixu.ui.speaker

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.repository.ZhixuGateway

class SpeakerController(
    private val sid: String,
    private val repo: ZhixuGateway,
    private val scope: CoroutineScope
) {
    private val _state = MutableStateFlow(SpeakerState(isLoadingNotes = true))
    val state: StateFlow<SpeakerState> = _state.asStateFlow()

    private val _builtinFontSp = MutableStateFlow(19f)
    val builtinFontSp: StateFlow<Float> = _builtinFontSp.asStateFlow()

    val appSettings: StateFlow<AppSettings> = repo.appSettingsFlow.stateIn(
        scope = scope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppSettings()
    )

    private var pollJob: Job? = null
    private var inFlight = false
    private var isForeground = false

    init {
        scope.launch {
            repo.builtinFontSpFlow.collect { _builtinFontSp.value = it }
        }
    }

    fun startPolling() {
        isForeground = true
        if (pollJob?.isActive == true) return
        pollJob = scope.launch {
            while (isActive && isForeground && !_state.value.ended) {
                tickOnce()
                delay(2200L)
            }
        }
    }

    fun stopPolling() {
        isForeground = false
        pollJob?.cancel()
        pollJob = null
    }

    fun forcePollNow() {
        if (!isForeground || _state.value.ended) return
        scope.launch { tickOnce() }
    }

    private suspend fun tickOnce() {
        if (inFlight || _state.value.ended) return
        inFlight = true
        try {
            val current = _state.value
            val currentNotes = current.notes
            if (currentNotes == null) {
                loadNotesAndSyncPdf()
            } else {
                val liveStatus = repo.getSpeakerStatus(sid)
                if (liveStatus.sourcesRevision != currentNotes.sourcesRevision) {
                    loadNotesAndSyncPdf()
                } else {
                    _state.value = SpeakerStateMachine.onStatusPoll(current, liveStatus)
                }
            }
        } catch (err: Throwable) {
            val statusCode = repo.httpStatusCode(err)
            if (statusCode != null && statusCode in setOf(401, 403, 404, 409, 410)) {
                if (statusCode in setOf(401, 403)) {
                    // Private speaker notes cleared on auth/permission error
                    _state.value = SpeakerState(ended = true, live = false, pdfLoadError = repo.formatError(err))
                } else {
                    _state.value = SpeakerStateMachine.onSessionEnded(_state.value)
                }
                pollJob?.cancel()
            } else {
                _state.value = SpeakerStateMachine.onNetworkPaused(_state.value)
            }
        } finally {
            inFlight = false
        }
    }

    private suspend fun loadNotesAndSyncPdf() {
        val nextNotes = repo.getSpeakerNotes(sid)
        val (rememberedSrc, dismissed, modeMap) = coroutineScope {
            val remDef = async { repo.getSpeakerSource(nextNotes.key) }
            val disDef = async { repo.getDismissedUnmappedIds() }
            val modesDef = async {
                nextNotes.sources.map { s ->
                    async { s.id to repo.getSpeakerReadingMode(nextNotes.key, s.id) }
                }.awaitAll().toMap()
            }
            Triple(remDef.await(), disDef.await(), modesDef.await())
        }

        val updated = SpeakerStateMachine.onNotesLoaded(
            prev = _state.value,
            nextNotes = nextNotes,
            rememberedSourceId = rememberedSrc,
            rememberedIndependent = { id -> modeMap[id] ?: false },
            dismissedIds = dismissed
        )
        _state.value = updated
        updated.selectedSource?.let { ensureSourceReady(it, nextNotes.sourcesRevision) }
    }

    private fun ensureSourceReady(source: SpeakerSource, revision: Int) {
        when {
            source.isPdf -> ensurePdfReady(source, revision)
            source.isHtmlDocument -> ensureHtmlReady(source, revision)
        }
    }

    fun retryLoadSource() {
        val current = _state.value
        val source = current.selectedSource ?: return
        val revision = current.notes?.sourcesRevision ?: return
        if (source.isPdf) {
            _state.value = current.copy(pdfLoadError = null)
        } else if (source.isHtmlDocument) {
            _state.value = current.copy(htmlLoadError = null)
        }
        ensureSourceReady(source, revision)
    }

    private fun ensurePdfReady(source: SpeakerSource, revision: Int) {
        if (!source.isPdf) return
        scope.launch {
            runCatching {
                repo.ensureSpeakerPdfCachedPath(source, revision)
            }.onSuccess { path ->
                if (_state.value.selectedSourceId == source.id) {
                    _state.value = _state.value.copy(
                        localPdfPath = path,
                        pdfLoadError = null
                    )
                }
            }.onFailure { err ->
                if (_state.value.selectedSourceId == source.id) {
                    _state.value = _state.value.copy(
                        pdfLoadError = repo.formatError(err)
                    )
                }
            }
        }
    }

    private fun ensureHtmlReady(source: SpeakerSource, revision: Int) {
        if (!source.isHtmlDocument) return
        scope.launch {
            runCatching {
                repo.ensureSpeakerHtmlCachedPath(source, revision)
            }.onSuccess { path ->
                if (_state.value.selectedSourceId == source.id) {
                    _state.value = _state.value.copy(
                        localHtmlPath = path,
                        htmlLoadError = null
                    )
                }
            }.onFailure { err ->
                if (_state.value.selectedSourceId == source.id) {
                    _state.value = _state.value.copy(
                        htmlLoadError = repo.formatError(err)
                    )
                }
            }
        }
    }

    fun movePage(delta: Int) {
        _state.value = SpeakerStateMachine.onLocalMove(_state.value, delta)
    }

    fun onPdfPageScrolled(page1Based: Int, totalPdfPages: Int? = null) {
        _state.value = SpeakerStateMachine.onPdfPageScrolled(_state.value, page1Based, totalPdfPages)
    }

    fun selectSource(sourceId: String) {
        val notes = _state.value.notes ?: return
        scope.launch {
            repo.setSpeakerSource(notes.key, sourceId)
            val rememberedInd = if (sourceId.isNotEmpty()) {
                repo.getSpeakerReadingMode(notes.key, sourceId)
            } else false
            val next = SpeakerStateMachine.onSelectSource(_state.value, sourceId, rememberedInd)
            _state.value = next
            next.selectedSource?.let { ensureSourceReady(it, notes.sourcesRevision) }
        }
    }

    fun toggleIndependentReading() {
        val current = _state.value
        val next = SpeakerStateMachine.onToggleIndependent(current)
        _state.value = next
        val key = current.notes?.key ?: return
        if (current.selectedSourceId.isNotEmpty()) {
            scope.launch {
                repo.setSpeakerReadingMode(key, current.selectedSourceId, next.independentReading)
            }
        }
    }

    fun resumeFollowingDesktop() {
        val current = _state.value
        val next = SpeakerStateMachine.onResumeFollow(current)
        _state.value = next
        val key = current.notes?.key ?: return
        if (current.selectedSourceId.isNotEmpty() && current.independentReading) {
            scope.launch {
                repo.setSpeakerReadingMode(key, current.selectedSourceId, false)
            }
        }
    }

    fun dismissUnmappedNotice() {
        val srcId = _state.value.selectedSourceId
        _state.value = SpeakerStateMachine.onDismissUnmappedNotice(_state.value)
        if (srcId.isNotEmpty()) {
            scope.launch { repo.addDismissedUnmappedId(srcId) }
        }
    }

    fun adjustBuiltinFont(deltaSp: Float) {
        scope.launch {
            repo.setBuiltinFontSp(_builtinFontSp.value + deltaSp)
        }
    }

    fun clear() {
        stopPolling()
    }
}
