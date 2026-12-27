package site.sangyong.zhixu.ui.agent

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import site.sangyong.zhixu.core.platform.platformRandomUuid
import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.AGENT_VISUAL_INTENT_FLOWCHART
import site.sangyong.zhixu.data.model.AgentAnnotationSelection
import site.sangyong.zhixu.data.model.AgentContextWindowDto
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentOutputParser
import site.sangyong.zhixu.data.model.AgentPaperSelection
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentStepItem
import site.sangyong.zhixu.data.model.AgentSurfaceStatusItem
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentUiContextPayload
import site.sangyong.zhixu.data.model.AgentUserActionPayload
import site.sangyong.zhixu.data.model.AgentWebSourceItem
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.data.repository.PreparedUploadFile
import site.sangyong.zhixu.data.repository.ZhixuGateway

data class SelectedPaperChip(
    val paperId: String,
    val title: String,
    val totalPages: Int,
    val selectedPages: List<Int> = emptyList() // empty = full paper
) {
    val label: String
        get() = when {
            selectedPages.isEmpty() -> "$title · 整篇"
            selectedPages.size == 1 -> "$title · 第 ${selectedPages.first()} 页"
            else -> "$title · 已选 ${selectedPages.size} 页"
        }
}

data class SelectedAnnotationChip(
    val annotationId: String,
    val paperId: String,
    val paperTitle: String,
    val page: Int,
    val quote: String,
    val noteText: String,
    val includeUnderstanding: Boolean = true
) {
    val label: String
        get() = "${paperTitle.take(12)} · 第${page}页批注"
}

data class AgentUiState(
    val aiEnabled: Boolean = true,
    val conversations: List<AgentConversationSummary> = emptyList(),
    val isLoadingConversations: Boolean = false,
    val historySearchQuery: String = "",
    val activeConversationId: String? = null,
    val isLoadingThread: Boolean = false,
    val thread: AgentConversationDetailResponse? = null,
    val latestTask: AgentTaskDto? = null,
    val streamingReply: String = "",
    val liveContextWindow: AgentContextWindowDto? = null,
    val liveAuxContextWindow: AgentContextWindowDto? = null,
    val composerText: String = "",
    val attachedPapers: List<SelectedPaperChip> = emptyList(),
    val attachedAnnotations: List<SelectedAnnotationChip> = emptyList(),
    val attachedFiles: List<AgentFileDto> = emptyList(),
    val visualIntent: String? = null,
    val availableResearchLayouts: List<String> = emptyList(),
    val researchLayout: String? = null,
    val webSearchAvailable: Boolean = false,
    val webSearchEnabled: Boolean = false,
    val uiContextAvailable: Boolean = false,
    val attachedUiContext: SelectedUiContextChip? = null,
    val myFiles: List<AgentFileDto> = emptyList(),
    val myFilesTotalBytes: Long = 0L,
    val isLoadingMyFiles: Boolean = false,
    val isUploadingFile: Boolean = false,
    val isSending: Boolean = false,
    val isCancelling: Boolean = false,
    val isRetrying: Boolean = false,
    val isApplyingHistory: Boolean = false,
    val isPreparingPreview: Boolean = false,
    val deletingConversationId: String? = null,
    val runningTaskSummary: RunningAgentBanner? = null,
    val liveSurfaces: Map<String, JsonObject> = emptyMap(),
    val liveSurfaceStatuses: Map<String, AgentSurfaceStatusItem> = emptyMap(),
    val turnWebSourcesCache: Map<String, List<AgentWebSourceItem>> = emptyMap(),
    val errorMessage: String? = null,
    val noticeMessage: String? = null
)

class AgentSessionCoordinator(
    private val repo: ZhixuGateway,
    private val onBackgroundTaskFinished: (RunningAgentBanner) -> Unit = {},
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
) {
    private val _uiState = MutableStateFlow(AgentUiState())
    val uiState: StateFlow<AgentUiState> = _uiState.asStateFlow()

    private var activeStream: CancellableStream? = null
    private var trackingJob: Job? = null
    private var resumeSyncJob: Job? = null
    private var backgroundWatcherJob: Job? = null
    private var backgroundWatchedTaskId: String? = null
    private var isAgentScreenVisible: Boolean = false
    private var lastNotifiedBannerKey: String? = null
    private var bootstrapped = false

    private var pendingOperationId: String? = null
    private var pendingActionKey: String? = null
    private val inFlightTurnWebSourceIds = mutableSetOf<String>()
    private val lastEventIdByTask = mutableMapOf<String, Int>()
    private var pendingActionOperationId: String? = null
    private var pendingRetryTaskId: String? = null
    private var pendingRetryOperationId: String? = null
    private var lastSyncedReplyLength: Int = 0
    private var lastCapabilitiesFetchMs: Long = 0L
    private var lastConversationsFetchMs: Long = 0L
    private val pendingDeltaBuffer = StringBuilder()
    private var pendingDeltaTaskId: String? = null
    private var deltaFlushJob: Job? = null
    private var lastDeltaFlushMs: Long = 0L
    private val webSearchByConversation = mutableMapOf<String, Boolean>()

    fun bootstrapIfNeeded(forceSessionRefresh: Boolean = false) {
        if (bootstrapped && !forceSessionRefresh) {
            refreshConversations()
            refreshCapabilities()
            return
        }
        bootstrapped = true
        scope.launch {
            runCatching {
                val session = repo.checkSession()
                _uiState.value = _uiState.value.copy(aiEnabled = session.aiEnabled)
                refreshCapabilities()
                val convs = repo.getAgentConversations()
                _uiState.value = _uiState.value.copy(conversations = convs)
                if (_uiState.value.activeConversationId == null) {
                    val running = convs.firstOrNull { it.state == "running" }
                    if (running != null &&
                        _uiState.value.attachedPapers.isEmpty() &&
                        _uiState.value.attachedAnnotations.isEmpty() &&
                        _uiState.value.attachedFiles.isEmpty() &&
                        _uiState.value.visualIntent == null &&
                        _uiState.value.composerText.isBlank()
                    ) {
                        openConversation(running.id)
                    }
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(errorMessage = repo.formatError(err))
            }
        }
    }

    fun setAgentScreenVisible(visible: Boolean) {
        if (isAgentScreenVisible == visible) return
        isAgentScreenVisible = visible
        val current = _uiState.value
        val nextBanner = AgentBannerReducer.resolveBannerOnAgentVisibilityChange(
            currentBanner = current.runningTaskSummary,
            visible = visible,
            activeConversationId = current.activeConversationId
        )
        if (nextBanner != current.runningTaskSummary) {
            _uiState.value = current.copy(runningTaskSummary = nextBanner)
        }
    }

    fun dismissTaskBanner() {
        val current = _uiState.value
        val banner = current.runningTaskSummary ?: return
        if (banner.isRunning) return
        _uiState.value = current.copy(runningTaskSummary = null)
    }

    fun openBannerTask(taskId: String) {
        val current = _uiState.value
        val banner = current.runningTaskSummary
        if (banner != null && !banner.isRunning && (banner.taskId == taskId || banner.conversationId == taskId)) {
            _uiState.value = current.copy(runningTaskSummary = null)
        }
        if (_uiState.value.latestTask?.id != taskId) {
            openConversation(taskId)
        }
    }

    fun resyncRunningTaskOnResume() {
        val current = _uiState.value
        if (current.latestTask?.state == "running") {
            resyncActiveTaskOnResume()
        } else if (current.runningTaskSummary?.isRunning == true) {
            refreshConversations()
        }
    }

    fun refreshConversationsIfStale(minIntervalMs: Long = 10_000L) {
        val now = currentEpochMillis()
        if (lastConversationsFetchMs > 0L && (now - lastConversationsFetchMs) < minIntervalMs) {
            return
        }
        refreshConversations()
    }

    fun refreshConversations() {
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoadingConversations = true)
            runCatching { repo.getAgentConversations() }
                .onSuccess { convs ->
                    lastConversationsFetchMs = currentEpochMillis()
                    val current = _uiState.value
                    var banner = current.runningTaskSummary
                    val running = convs.firstOrNull { it.state == "running" }
                    if (banner == null || current.latestTask?.state != "running") {
                        if (running != null && backgroundWatchedTaskId != running.id) {
                            startBackgroundWatcher(running)
                            banner = _uiState.value.runningTaskSummary
                        } else if (running == null && backgroundWatchedTaskId == null) {
                            banner = AgentBannerReducer.resolveBannerOnConversationList(
                                currentBanner = banner,
                                conversations = convs,
                                isAgentScreenVisible = isAgentScreenVisible,
                                activeConversationId = current.activeConversationId
                            )
                        }
                    }
                    publishState(
                        _uiState.value.copy(
                            conversations = convs,
                            isLoadingConversations = false,
                            runningTaskSummary = banner
                        )
                    )
                }
                .onFailure {
                    _uiState.value = _uiState.value.copy(isLoadingConversations = false)
                }
        }
    }

    fun resyncActiveTaskOnResume() {
        val current = _uiState.value
        val task = current.latestTask ?: return
        if (current.isLoadingThread || current.isSending || resumeSyncJob?.isActive == true) return
        resumeSyncJob = scope.launch {
            syncSingleTask(
                taskId = task.id,
                restartTracking = task.state == "running",
                forceReplyFromServer = true
            )
        }
    }

    fun updateHistorySearch(query: String) {
        _uiState.value = _uiState.value.copy(historySearchQuery = query)
    }

    fun updateComposerText(text: String) {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(composerText = text, errorMessage = null)
    }

    fun setFlowchartIntent(enabled: Boolean) {
        val next = if (enabled) AGENT_VISUAL_INTENT_FLOWCHART else null
        val nextLayout = if (enabled) null else _uiState.value.researchLayout
        if (_uiState.value.visualIntent == next && _uiState.value.researchLayout == nextLayout) return
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            visualIntent = next,
            researchLayout = nextLayout,
            errorMessage = null
        )
    }

    fun toggleFlowchartIntent() {
        setFlowchartIntent(_uiState.value.visualIntent != AGENT_VISUAL_INTENT_FLOWCHART)
    }

    fun clearVisualIntent() {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(visualIntent = null)
    }

    fun setResearchLayout(layout: String?) {
        val allowed = _uiState.value.availableResearchLayouts
        val normalized = layout?.takeIf { it in allowed }
        val nextIntent = if (normalized != null) null else _uiState.value.visualIntent
        if (_uiState.value.researchLayout == normalized && _uiState.value.visualIntent == nextIntent) return
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            researchLayout = normalized,
            visualIntent = nextIntent,
            errorMessage = null
        )
    }

    fun clearResearchLayout() {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(researchLayout = null)
    }

    fun refreshCapabilitiesIfStale(minIntervalMs: Long = 300_000L) {
        val now = currentEpochMillis()
        if (lastCapabilitiesFetchMs > 0L && (now - lastCapabilitiesFetchMs) < minIntervalMs) {
            return
        }
        refreshCapabilities()
    }

    fun refreshCapabilities() {
        scope.launch {
            val caps = runCatching { repo.getAgentCapabilities() }.getOrNull()
            if (caps != null) {
                lastCapabilitiesFetchMs = currentEpochMillis()
            }
            val webAvailable = caps?.webSearchAvailable ?: false
            val uiCtxAvailable = caps?.uiContextAvailable ?: false
            val layouts = caps?.availableResearchLayouts.orEmpty()
            val current = _uiState.value
            _uiState.value = current.copy(
                availableResearchLayouts = layouts,
                researchLayout = current.researchLayout?.takeIf { it in layouts },
                webSearchAvailable = webAvailable,
                webSearchEnabled = if (webAvailable) current.webSearchEnabled else false,
                uiContextAvailable = uiCtxAvailable,
                attachedUiContext = if (uiCtxAvailable) current.attachedUiContext else null
            )
        }
    }

    fun attachUiContext(chip: SelectedUiContextChip) {
        val current = _uiState.value
        if (!current.uiContextAvailable) return
        pendingOperationId = null
        val defaultPrompt = chip.defaultPrompt
        val nextText = if (current.composerText.isBlank() && !defaultPrompt.isNullOrBlank()) {
            defaultPrompt
        } else {
            current.composerText
        }
        _uiState.value = current.copy(
            attachedUiContext = chip,
            composerText = nextText,
            errorMessage = null
        )
    }

    fun clearUiContext() {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(attachedUiContext = null)
    }

    fun setWebSearchEnabled(enabled: Boolean) {
        val current = _uiState.value
        val next = enabled && current.webSearchAvailable
        if (current.webSearchEnabled == next) return
        pendingOperationId = null
        current.activeConversationId?.takeIf { it.isNotBlank() }?.let { cid ->
            webSearchByConversation[cid] = next
        }
        _uiState.value = current.copy(webSearchEnabled = next, errorMessage = null)
    }

    fun toggleWebSearch() {
        setWebSearchEnabled(!_uiState.value.webSearchEnabled)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    fun clearNotice() {
        _uiState.value = _uiState.value.copy(noticeMessage = null)
    }

    fun startNewConversation(keepAttachments: Boolean = false) {
        detachForegroundTracking()
        pendingOperationId = null
        pendingActionKey = null
        pendingActionOperationId = null
        pendingRetryTaskId = null
        pendingRetryOperationId = null
        lastSyncedReplyLength = 0
        val current = _uiState.value
        _uiState.value = current.copy(
            activeConversationId = null,
            isLoadingThread = false,
            thread = null,
            latestTask = null,
            streamingReply = "",
            liveContextWindow = null,
            liveAuxContextWindow = null,
            composerText = "",
            attachedPapers = if (keepAttachments) current.attachedPapers else emptyList(),
            attachedAnnotations = if (keepAttachments) current.attachedAnnotations else emptyList(),
            attachedFiles = if (keepAttachments) current.attachedFiles else emptyList(),
            visualIntent = null,
            researchLayout = null,
            webSearchEnabled = false,
            attachedUiContext = null,
            isSending = false,
            isCancelling = false,
            isRetrying = false,
            liveSurfaces = emptyMap(),
            liveSurfaceStatuses = emptyMap(),
            errorMessage = null
        )
    }

    fun openConversation(taskOrConversationId: String) {
        detachForegroundTracking()
        pendingOperationId = null
        pendingActionKey = null
        pendingActionOperationId = null
        pendingRetryTaskId = null
        pendingRetryOperationId = null
        lastSyncedReplyLength = 0
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isLoadingThread = true,
                liveSurfaces = emptyMap(),
                liveSurfaceStatuses = emptyMap(),
                errorMessage = null
            )
            runCatching {
                val task = repo.getAgentTask(taskOrConversationId)
                val thread = repo.getAgentConversation(task.id)
                task to thread
            }.onSuccess { (task, thread) ->
                val latest = if (thread.latestTask.id == task.id) task else thread.latestTask
                if (latest.id == backgroundWatchedTaskId) {
                    backgroundWatcherJob?.cancel()
                    backgroundWatcherJob = null
                    backgroundWatchedTaskId = null
                }
                applyLoadedThread(latest, thread, restoreSelections = true)
                startLiveTracking(latest)
                refreshConversations()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isLoadingThread = false,
                    errorMessage = repo.formatError(err)
                )
            }
        }
    }

    fun prepareFromPaper(paperId: String, title: String, totalPages: Int, currentPage: Int) {
        val keepIntent = _uiState.value.visualIntent
        startNewConversation(keepAttachments = false)
        _uiState.value = _uiState.value.copy(
            visualIntent = keepIntent,
            attachedPapers = listOf(
                SelectedPaperChip(
                    paperId = paperId,
                    title = title,
                    totalPages = totalPages.coerceAtLeast(1),
                    selectedPages = listOf(currentPage.coerceIn(1, totalPages.coerceAtLeast(1)))
                )
            )
        )
    }

    fun prepareFromAnnotation(paperId: String, paperTitle: String, annotation: PaperAnnotationDto) {
        val keepIntent = _uiState.value.visualIntent
        startNewConversation(keepAttachments = false)
        _uiState.value = _uiState.value.copy(
            visualIntent = keepIntent,
            attachedAnnotations = listOf(
                SelectedAnnotationChip(
                    annotationId = annotation.id,
                    paperId = paperId,
                    paperTitle = paperTitle,
                    page = annotation.page,
                    quote = annotation.quote,
                    noteText = annotation.text,
                    includeUnderstanding = annotation.text.isNotBlank()
                )
            )
        )
    }

    fun prepareFromPaperQuote(
        paperId: String,
        title: String,
        totalPages: Int,
        currentPage: Int,
        quote: String
    ) {
        val keepIntent = _uiState.value.visualIntent
        startNewConversation(keepAttachments = false)
        val clampedTotal = totalPages.coerceAtLeast(1)
        val clampedPage = currentPage.coerceIn(1, clampedTotal)
        _uiState.value = _uiState.value.copy(
            visualIntent = keepIntent,
            composerText = buildPaperQuotePrompt(clampedPage, quote),
            attachedPapers = listOf(
                SelectedPaperChip(
                    paperId = paperId,
                    title = title,
                    totalPages = clampedTotal,
                    selectedPages = listOf(clampedPage)
                )
            )
        )
    }

    companion object {
        fun buildPaperQuotePrompt(page: Int, quote: String): String {
            val cleaned = quote.trim().take(1200)
            return if (cleaned.isEmpty()) {
                "请帮我解析第 $page 页的重点内容。"
            } else {
                "请结合第 $page 页内容，帮我解释下面这段原文：\n> $cleaned\n"
            }
        }
    }

    fun prepareFromSharedText(sharedText: String) {
        val current = _uiState.value
        val running = current.latestTask?.state == "running"
        if (running) {
            startNewConversation(keepAttachments = false)
        }
        val cleaned = sharedText.trim()
        if (cleaned.isBlank()) return
        val existing = _uiState.value.composerText
        val merged = if (existing.isBlank()) cleaned else "$existing\n$cleaned"
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(composerText = merged.take(2000), errorMessage = null)
    }

    fun togglePaperScope(paperId: String, singlePageFallback: Int? = null) {
        pendingOperationId = null
        val list = _uiState.value.attachedPapers.map { chip ->
            if (chip.paperId != paperId) chip
            else if (chip.selectedPages.isNotEmpty()) chip.copy(selectedPages = emptyList())
            else if (singlePageFallback != null) chip.copy(selectedPages = listOf(singlePageFallback.coerceIn(1, chip.totalPages)))
            else chip
        }
        _uiState.value = _uiState.value.copy(attachedPapers = list)
    }

    fun updatePaperPages(paperId: String, title: String, totalPages: Int, pages: List<Int>) {
        pendingOperationId = null
        val current = _uiState.value.attachedPapers.toMutableList()
        val idx = current.indexOfFirst { it.paperId == paperId }
        val chip = SelectedPaperChip(
            paperId = paperId,
            title = title,
            totalPages = totalPages.coerceAtLeast(1),
            selectedPages = pages
        )
        if (idx >= 0) {
            current[idx] = chip
        } else {
            if (current.size >= 3) {
                _uiState.value = _uiState.value.copy(errorMessage = "一次最多选择 3 篇论文。")
                return
            }
            current.add(chip)
        }
        _uiState.value = _uiState.value.copy(attachedPapers = current, errorMessage = null)
    }

    fun removePaper(paperId: String) {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            attachedPapers = _uiState.value.attachedPapers.filterNot { it.paperId == paperId }
        )
    }

    fun toggleAnnotation(chip: SelectedAnnotationChip) {
        pendingOperationId = null
        val current = _uiState.value.attachedAnnotations.toMutableList()
        val idx = current.indexOfFirst { it.annotationId == chip.annotationId }
        if (idx >= 0) {
            current.removeAt(idx)
        } else {
            if (current.size >= 20) {
                _uiState.value = _uiState.value.copy(errorMessage = "一次最多选择 20 条批注。")
                return
            }
            current.add(chip)
        }
        _uiState.value = _uiState.value.copy(attachedAnnotations = current, errorMessage = null)
    }

    fun updateAnnotationUnderstanding(annotationId: String, include: Boolean) {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            attachedAnnotations = _uiState.value.attachedAnnotations.map {
                if (it.annotationId == annotationId) it.copy(includeUnderstanding = include) else it
            }
        )
    }

    fun removeAnnotation(annotationId: String) {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            attachedAnnotations = _uiState.value.attachedAnnotations.filterNot { it.annotationId == annotationId }
        )
    }

    fun toggleAttachedFile(file: AgentFileDto) {
        pendingOperationId = null
        val current = _uiState.value.attachedFiles.toMutableList()
        val idx = current.indexOfFirst { it.id == file.id }
        if (idx >= 0) {
            current.removeAt(idx)
        } else {
            if (current.size >= 8) {
                _uiState.value = _uiState.value.copy(errorMessage = "一次最多选择 8 个附件。")
                return
            }
            current.add(file)
        }
        _uiState.value = _uiState.value.copy(attachedFiles = current, errorMessage = null)
    }

    fun removeAttachedFile(fileId: String) {
        pendingOperationId = null
        _uiState.value = _uiState.value.copy(
            attachedFiles = _uiState.value.attachedFiles.filterNot { it.id == fileId }
        )
    }

    fun loadMyFiles() {
        scope.launch {
            _uiState.value = _uiState.value.copy(isLoadingMyFiles = true)
            runCatching { repo.getAgentFiles() }
                .onSuccess { res ->
                    _uiState.value = _uiState.value.copy(
                        myFiles = res.files,
                        myFilesTotalBytes = res.totalBytes,
                        isLoadingMyFiles = false
                    )
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isLoadingMyFiles = false,
                        errorMessage = repo.formatError(err)
                    )
                }
        }
    }

    fun deleteMyFile(fileId: String) {
        scope.launch {
            runCatching { repo.deleteAgentFile(fileId) }
                .onSuccess {
                    _uiState.value = _uiState.value.copy(
                        myFiles = _uiState.value.myFiles.filterNot { it.id == fileId },
                        attachedFiles = _uiState.value.attachedFiles.filterNot { it.id == fileId },
                        noticeMessage = "附件已删除"
                    )
                    loadMyFiles()
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(errorMessage = repo.formatError(err))
                }
        }
    }

    fun uploadAndAttachPrepared(
        itemCount: Int,
        startNewIfBusy: Boolean = false,
        prepareAt: suspend (Int) -> PreparedUploadFile,
        cleanup: (PreparedUploadFile) -> Unit = {}
    ) {
        if (itemCount <= 0) return
        scope.launch {
            if (startNewIfBusy && _uiState.value.latestTask?.state == "running") {
                startNewConversation(keepAttachments = false)
            }
            if (_uiState.value.attachedFiles.size + itemCount > 8) {
                _uiState.value = _uiState.value.copy(errorMessage = "一次最多选择 8 个附件。")
                return@launch
            }
            _uiState.value = _uiState.value.copy(isUploadingFile = true, errorMessage = null)
            val uploaded = mutableListOf<AgentFileDto>()
            try {
                for (index in 0 until itemCount) {
                    val prepared = prepareAt(index)
                    try {
                        val fileDto = repo.uploadAgentFilePath(
                            localPath = prepared.localPath,
                            displayFileName = prepared.displayName,
                            mimeType = prepared.mimeType
                        )
                        uploaded.add(fileDto)
                    } finally {
                        cleanup(prepared)
                    }
                }
                pendingOperationId = null
                _uiState.value = _uiState.value.copy(
                    isUploadingFile = false,
                    attachedFiles = (_uiState.value.attachedFiles + uploaded).distinctBy { it.id }.take(8),
                    noticeMessage = "已上传 ${uploaded.size} 个附件"
                )
                loadMyFiles()
            } catch (t: Throwable) {
                // Rollback partial uploads of this batch so user quota isn't wasted
                uploaded.forEach { runCatching { repo.deleteAgentFile(it.id) } }
                _uiState.value = _uiState.value.copy(
                    isUploadingFile = false,
                    errorMessage = repo.formatError(t)
                )
            }
        }
    }

    fun sendMessage() {
        val current = _uiState.value
        if (!current.aiEnabled) {
            _uiState.value = current.copy(errorMessage = "当前账号尚未开启 AI 助手权限。")
            return
        }
        if (current.isSending || current.latestTask?.state == "running" || current.isApplyingHistory) return
        if (current.latestTask?.legacyDisabled == true) {
            _uiState.value = current.copy(errorMessage = "旧版对话已关闭，请点击右上角开始新对话。")
            return
        }
        val text = current.composerText.trim()
        if (text.isEmpty()) {
            _uiState.value = current.copy(errorMessage = "先输入一条消息。")
            return
        }
        if (text.length > 2000) {
            _uiState.value = current.copy(errorMessage = "单条消息不能超过 2000 字。")
            return
        }

        val opId = pendingOperationId ?: platformRandomUuid().also { pendingOperationId = it }
        val useWebSearch = current.webSearchAvailable && current.webSearchEnabled
        val convId = current.thread?.conversationId
        val activeUiContext = current.attachedUiContext?.payload?.takeIf {
            current.uiContextAvailable && !convId.isNullOrBlank()
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isSending = true,
                liveSurfaces = emptyMap(),
                liveSurfaceStatuses = emptyMap(),
                errorMessage = null
            )
            try {
                val createdTask = repo.sendAgentMessage(
                    instruction = text,
                    operationId = opId,
                    conversationId = convId,
                    papers = current.attachedPapers.map { AgentPaperSelection(it.paperId, it.selectedPages) },
                    annotations = current.attachedAnnotations.map {
                        AgentAnnotationSelection(it.annotationId, it.includeUnderstanding)
                    },
                    fileIds = current.attachedFiles.map { it.id },
                    draftRevision = current.thread?.draft?.revision,
                    slideId = current.thread?.draft?.firstSlideId,
                    visualIntent = current.visualIntent,
                    researchLayout = if (current.visualIntent == null) current.researchLayout else null,
                    webSearch = useWebSearch,
                    uiContext = activeUiContext
                )
                pendingOperationId = null
                lastSyncedReplyLength = 0
                val thread = runCatching { repo.getAgentConversation(createdTask.id) }.getOrNull()
                val resolvedConvId = thread?.conversationId
                    ?: createdTask.conversationId.ifBlank { createdTask.id }
                webSearchByConversation[resolvedConvId] = useWebSearch
                if (thread != null) {
                    applyLoadedThread(thread.latestTask, thread, restoreSelections = false)
                } else {
                    _uiState.value = _uiState.value.copy(
                        activeConversationId = resolvedConvId,
                        latestTask = createdTask,
                        streamingReply = AgentOutputParser.replyText(createdTask.output),
                        liveContextWindow = createdTask.contextWindow,
                        liveAuxContextWindow = createdTask.auxiliaryContextWindow,
                        runningTaskSummary = buildBanner(createdTask)
                    )
                }
                _uiState.value = _uiState.value.copy(
                    composerText = "",
                    visualIntent = null,
                    researchLayout = null,
                    attachedUiContext = null,
                    webSearchEnabled = useWebSearch,
                    isSending = false
                )
                startLiveTracking(thread?.latestTask ?: createdTask)
                refreshConversations()
            } catch (t: Throwable) {
                val apiErr = repo.parseApiError(t)
                val uiContextCodes = setOf(
                    "invalid_ui_context",
                    "ui_context_source_not_found",
                    "ui_context_stale",
                    "ui_context_unavailable"
                )
                if (apiErr.httpStatus == 409 || apiErr.code in uiContextCodes) {
                    pendingOperationId = null
                    if (apiErr.httpStatus == 409 || apiErr.code == "ui_context_source_not_found") {
                        _uiState.value.latestTask?.id?.let { tid ->
                            runCatching { repo.getAgentConversation(tid) }.getOrNull()?.let { refreshed ->
                                applyLoadedThread(refreshed.latestTask, refreshed, restoreSelections = false)
                            }
                        }
                    }
                }
                val isWebSearchUnavailable =
                    apiErr.httpStatus == 503 && apiErr.code == "web_search_unavailable"
                if (isWebSearchUnavailable) {
                    pendingOperationId = null
                }
                val message = when {
                    apiErr.code in uiContextCodes ->
                        "${apiErr.message}（已保留输入与选中项）"
                    isWebSearchUnavailable && apiErr.message.contains("关闭") ->
                        "${apiErr.message}（已保留输入）"
                    isWebSearchUnavailable ->
                        "${apiErr.message}（已保留输入，关闭「联网搜索」后可直接重发）"
                    else -> "${apiErr.message}（已保留输入，可直接重发）"
                }
                _uiState.value = _uiState.value.copy(
                    isSending = false,
                    errorMessage = message
                )
            }
        }
    }

    fun cancelCurrentTask() {
        val tid = _uiState.value.latestTask?.id ?: return
        if (_uiState.value.isCancelling) return
        scope.launch {
            _uiState.value = _uiState.value.copy(isCancelling = true, errorMessage = null)
            runCatching {
                val updated = repo.cancelAgentTask(tid)
                val thread = runCatching { repo.getAgentConversation(tid) }.getOrNull()
                updated to thread
            }.onSuccess { (updated, thread) ->
                if (thread != null) {
                    applyLoadedThread(updated, thread, restoreSelections = false)
                } else {
                    _uiState.value = _uiState.value.copy(latestTask = updated)
                }
                _uiState.value = _uiState.value.copy(isCancelling = false)
                refreshConversations()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isCancelling = false,
                    errorMessage = repo.formatError(err)
                )
            }
        }
    }

    fun retryCurrentTask() {
        val task = _uiState.value.latestTask ?: return
        if (_uiState.value.isRetrying || task.state == "running") return
        val opId = if (pendingRetryTaskId == task.id && pendingRetryOperationId != null) {
            pendingRetryOperationId!!
        } else {
            platformRandomUuid().also {
                pendingRetryTaskId = task.id
                pendingRetryOperationId = it
            }
        }
        scope.launch {
            _uiState.value = _uiState.value.copy(
                isRetrying = true,
                liveSurfaces = emptyMap(),
                liveSurfaceStatuses = emptyMap(),
                errorMessage = null
            )
            runCatching {
                val updated = repo.retryAgentTask(task.id, opId)
                val thread = runCatching { repo.getAgentConversation(updated.id) }.getOrNull()
                updated to thread
            }.onSuccess { (updated, thread) ->
                pendingRetryTaskId = null
                pendingRetryOperationId = null
                val resolved = thread?.latestTask ?: updated
                if (thread != null) {
                    applyLoadedThread(resolved, thread, restoreSelections = false)
                } else {
                    _uiState.value = _uiState.value.copy(latestTask = resolved)
                }
                _uiState.value = _uiState.value.copy(isRetrying = false)
                startLiveTracking(resolved)
                refreshConversations()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isRetrying = false,
                    errorMessage = repo.formatError(err)
                )
            }
        }
    }

    fun undoOrRedoDraft(direction: String) {
        val current = _uiState.value
        val draft = current.thread?.draft ?: return
        val tid = current.latestTask?.id ?: return
        if (current.isApplyingHistory || current.latestTask.state == "running") return
        scope.launch {
            _uiState.value = _uiState.value.copy(isApplyingHistory = true, errorMessage = null)
            runCatching {
                repo.applyDraftHistory(
                    draftId = draft.draftId,
                    direction = direction,
                    revision = draft.revision,
                    operationId = platformRandomUuid()
                )
                repo.getAgentConversation(tid)
            }.onSuccess { updatedThread ->
                applyLoadedThread(updatedThread.latestTask, updatedThread, restoreSelections = false)
                _uiState.value = _uiState.value.copy(
                    isApplyingHistory = false,
                    noticeMessage = if (direction == "undo") "已撤销最近一次 AI 修改" else "已重做修改"
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isApplyingHistory = false,
                    errorMessage = repo.formatError(err)
                )
            }
        }
    }

    fun deleteConversation(conversationId: String) {
        if (_uiState.value.deletingConversationId != null) return
        scope.launch {
            _uiState.value = _uiState.value.copy(deletingConversationId = conversationId, errorMessage = null)
            runCatching { repo.deleteAgentConversation(conversationId) }
                .onSuccess {
                    if (_uiState.value.activeConversationId == conversationId) {
                        startNewConversation(keepAttachments = false)
                    }
                    val nextBanner = _uiState.value.runningTaskSummary?.takeUnless {
                        it.conversationId == conversationId || it.taskId == conversationId
                    }
                    val remainingConvs = _uiState.value.conversations.filterNot {
                        it.conversationId == conversationId || it.id == conversationId
                    }
                    _uiState.value = _uiState.value.copy(
                        conversations = remainingConvs,
                        deletingConversationId = null,
                        runningTaskSummary = nextBanner,
                        noticeMessage = "对话已删除"
                    )
                    refreshConversations()
                }
                .onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        deletingConversationId = null,
                        errorMessage = repo.formatError(err)
                    )
                }
        }
    }

    suspend fun loadTurnTaskDetail(taskId: String): AgentTaskDto {
        val task = repo.getAgentTask(taskId)
        val sources = AgentOutputParser.webSources(task.output)
        _uiState.value = _uiState.value.copy(
            turnWebSourcesCache = _uiState.value.turnWebSourcesCache + (taskId to sources)
        )
        return task
    }

    fun ensureTurnWebSources(taskId: String) {
        if (taskId.isBlank() || _uiState.value.turnWebSourcesCache.containsKey(taskId)) return
        if (!inFlightTurnWebSourceIds.add(taskId)) return
        scope.launch {
            try {
                val task = repo.getAgentTask(taskId)
                val sources = AgentOutputParser.webSources(task.output)
                _uiState.value = _uiState.value.copy(
                    turnWebSourcesCache = _uiState.value.turnWebSourcesCache + (taskId to sources)
                )
            } catch (_: Throwable) {
                // Keep Timeline fallback quiet if historical task detail cannot be loaded
            } finally {
                inFlightTurnWebSourceIds.remove(taskId)
            }
        }
    }

    suspend fun requestInstantDraftPreview(draftId: String): Pair<String, String> {
        _uiState.value = _uiState.value.copy(isPreparingPreview = true, errorMessage = null)
        return try {
            val res = repo.createDraftPreview(draftId)
            val origin = repo.currentOrigin()
            val fullUrl = if (res.url.startsWith("http://") || res.url.startsWith("https://")) {
                res.url
            } else {
                origin + res.url
            }
            val title = _uiState.value.thread?.title?.takeIf { it.isNotBlank() } ?: "演示草稿预览"
            _uiState.value = _uiState.value.copy(isPreparingPreview = false)
            title to fullUrl
        } catch (t: Throwable) {
            _uiState.value = _uiState.value.copy(
                isPreparingPreview = false,
                errorMessage = repo.formatError(t)
            )
            throw t
        }
    }

    suspend fun requestPdfDraftPreviewPath(draftId: String): Pair<String, String> {
        _uiState.value = _uiState.value.copy(isPreparingPreview = true, errorMessage = null)
        return try {
            val path = repo.exportDeckToPdfPath(isDraft = true, targetId = draftId)
            val title = _uiState.value.thread?.title?.takeIf { it.isNotBlank() } ?: "演示 PDF"
            _uiState.value = _uiState.value.copy(isPreparingPreview = false)
            title to path
        } catch (t: Throwable) {
            _uiState.value = _uiState.value.copy(
                isPreparingPreview = false,
                errorMessage = repo.formatError(t)
            )
            throw t
        }
    }

    suspend fun downloadArtifactToCachePath(file: AgentFileDto, keyHint: String = ""): String {
        val url = if (file.url.isNotBlank()) file.url else "/api/agent/files/${file.id}"
        return repo.downloadAgentArtifactPath(url, file.name, keyHint.ifBlank { file.id })
    }

    suspend fun downloadCsvMeanResultPath(taskId: String): String {
        return repo.downloadAgentArtifactPath("/api/agent/tasks/$taskId/mean.csv", "mean-result.csv", taskId)
    }

    fun handleSurfaceAction(action: AgentSurfaceAction) {
        when (action.actionName) {
            "send_prompt" -> {
                val prompt = action.context["prompt"]?.trim().orEmpty()
                val current = _uiState.value
                if (prompt.isEmpty() || current.latestTask?.state != "answered" ||
                    current.isSending || current.isApplyingHistory || !current.aiEnabled) return
                if (current.composerText.isNotBlank() || pendingOperationId != null) {
                    _uiState.value = current.copy(noticeMessage = "请先发送或清空正在编辑的消息。")
                    return
                }
                updateComposerText(prompt)
                sendMessage()
            }
            "user_action" -> submitSurfaceUserAction(action)
            else -> {
                val label = action.context["label"]?.takeIf { it.isNotBlank() } ?: action.actionName
                _uiState.value = _uiState.value.copy(noticeMessage = "已记录交互动作：$label")
            }
        }
    }

    private fun submitSurfaceUserAction(action: AgentSurfaceAction) {
        val current = _uiState.value
        val sourceTask = current.latestTask ?: return
        val actionType = action.actionType?.takeIf { it.isNotBlank() } ?: return
        val values = action.values ?: return
        if (!current.aiEnabled) {
            _uiState.value = current.copy(errorMessage = "当前账号尚未开启 AI 助手权限。")
            return
        }
        if (current.isSending || sourceTask.state != "answered" || current.isApplyingHistory) return
        if (sourceTask.legacyDisabled) {
            _uiState.value = current.copy(errorMessage = "旧版对话已关闭，请点击右上角开始新对话。")
            return
        }
        val conversationId = current.thread?.conversationId ?: sourceTask.conversationId.takeIf { it.isNotBlank() } ?: return

        val actionKey = "${sourceTask.id}|${action.surfaceId}|${action.componentId}|$actionType|$values"
        val opId = if (pendingActionKey == actionKey && pendingActionOperationId != null) {
            pendingActionOperationId!!
        } else {
            platformRandomUuid().also {
                pendingActionKey = actionKey
                pendingActionOperationId = it
            }
        }

        val payload = AgentUserActionPayload(
            surfaceId = action.surfaceId,
            sourceTaskId = sourceTask.id,
            componentId = action.componentId,
            action = actionType,
            values = values
        )

        scope.launch {
            _uiState.value = _uiState.value.copy(isSending = true, errorMessage = null)
            try {
                val createdTask = repo.sendAgentMessage(
                    instruction = action.previewInstruction.orEmpty(),
                    operationId = opId,
                    conversationId = conversationId,
                    draftRevision = current.thread?.draft?.revision,
                    slideId = null,
                    userAction = payload
                )
                pendingActionKey = null
                pendingActionOperationId = null
                lastSyncedReplyLength = 0
                _uiState.value = _uiState.value.copy(
                    liveSurfaces = emptyMap(),
                    liveSurfaceStatuses = emptyMap()
                )
                val thread = runCatching { repo.getAgentConversation(createdTask.id) }.getOrNull()
                if (thread != null) {
                    applyLoadedThread(thread.latestTask, thread, restoreSelections = false)
                } else {
                    _uiState.value = _uiState.value.copy(
                        activeConversationId = createdTask.conversationId.ifBlank { createdTask.id },
                        latestTask = createdTask,
                        streamingReply = AgentOutputParser.replyText(createdTask.output),
                        liveContextWindow = createdTask.contextWindow,
                        liveAuxContextWindow = createdTask.auxiliaryContextWindow,
                        runningTaskSummary = buildBanner(createdTask)
                    )
                }
                _uiState.value = _uiState.value.copy(isSending = false)
                startLiveTracking(thread?.latestTask ?: createdTask)
                refreshConversations()
            } catch (t: Throwable) {
                val apiErr = repo.parseApiError(t)
                val shouldClearActionOp = apiErr.httpStatus == 404 ||
                    apiErr.httpStatus == 409 ||
                    apiErr.httpStatus == 422 ||
                    apiErr.code in setOf(
                        "invalid_user_action",
                        "action_source_not_found",
                        "action_stale",
                        "action_already_submitted",
                        "operation_conflict",
                        "action_unavailable"
                    )
                if (shouldClearActionOp) {
                    pendingActionKey = null
                    pendingActionOperationId = null
                }
                val shouldRefreshThread = apiErr.httpStatus == 404 ||
                    apiErr.httpStatus == 409 ||
                    apiErr.code in setOf(
                        "action_source_not_found",
                        "action_stale",
                        "action_already_submitted",
                        "operation_conflict"
                    )
                if (shouldRefreshThread) {
                    runCatching { repo.getAgentConversation(sourceTask.id) }.getOrNull()?.let { refreshed ->
                        applyLoadedThread(refreshed.latestTask, refreshed, restoreSelections = false)
                    }
                }
                _uiState.value = _uiState.value.copy(
                    isSending = false,
                    errorMessage = apiErr.message
                )
            }
        }
    }

    fun clearOnLogout() {
        closeForegroundHandles()
        backgroundWatcherJob?.cancel()
        backgroundWatcherJob = null
        backgroundWatchedTaskId = null
        isAgentScreenVisible = false
        lastNotifiedBannerKey = null
        bootstrapped = false
        pendingOperationId = null
        pendingActionKey = null
        pendingActionOperationId = null
        pendingRetryTaskId = null
        pendingRetryOperationId = null
        lastSyncedReplyLength = 0
        webSearchByConversation.clear()
        inFlightTurnWebSourceIds.clear()
        lastEventIdByTask.clear()
        _uiState.value = AgentUiState()
    }

    private fun clearPendingDeltas() {
        deltaFlushJob?.cancel()
        deltaFlushJob = null
        pendingDeltaBuffer.setLength(0)
        pendingDeltaTaskId = null
    }

    private fun flushPendingDeltas(expectedTaskId: String? = null) {
        deltaFlushJob?.cancel()
        deltaFlushJob = null
        if (pendingDeltaBuffer.isEmpty()) return
        val targetId = pendingDeltaTaskId
        val chunk = pendingDeltaBuffer.toString()
        pendingDeltaBuffer.setLength(0)
        pendingDeltaTaskId = null
        if (expectedTaskId != null && targetId != null && targetId != expectedTaskId) return
        if (targetId != null && _uiState.value.latestTask?.id != targetId) return
        val nextReply = _uiState.value.streamingReply + chunk
        lastSyncedReplyLength = nextReply.length
        lastDeltaFlushMs = currentEpochMillis()
        _uiState.value = _uiState.value.copy(streamingReply = nextReply)
    }

    private fun closeForegroundHandles() {
        clearPendingDeltas()
        activeStream?.cancel()
        activeStream = null
        trackingJob?.cancel()
        trackingJob = null
        resumeSyncJob?.cancel()
        resumeSyncJob = null
    }

    private fun detachForegroundTracking() {
        val currentRunning = _uiState.value.latestTask
        closeForegroundHandles()
        if (currentRunning != null && currentRunning.state == "running") {
            startBackgroundWatcher(
                AgentConversationSummary(
                    conversationId = currentRunning.conversationId.ifBlank { currentRunning.id },
                    id = currentRunning.id,
                    kind = currentRunning.kind,
                    state = currentRunning.state,
                    updated = currentRunning.updated,
                    title = currentRunning.title.ifBlank { currentRunning.instruction.take(36) }
                )
            )
        }
    }

    private fun startBackgroundWatcher(summary: AgentConversationSummary) {
        backgroundWatcherJob?.cancel()
        backgroundWatchedTaskId = summary.id
        backgroundWatcherJob = scope.launch {
            _uiState.value = _uiState.value.copy(
                runningTaskSummary = RunningAgentBanner(
                    conversationId = summary.conversationId,
                    taskId = summary.id,
                    title = summary.title.ifBlank { "AI 任务进行中" },
                    stageLabel = "正在处理",
                    startedAtMs = currentEpochMillis(),
                    serverElapsedSec = 0
                )
            )
            while (isActive) {
                delay(2200L)
                val task = runCatching { repo.getAgentTask(summary.id) }.getOrNull() ?: continue
                if (task.state == "running") {
                    _uiState.value = _uiState.value.copy(
                        runningTaskSummary = buildBanner(task)
                    )
                } else {
                    backgroundWatchedTaskId = null
                    val current = _uiState.value
                    val nextBanner = AgentBannerReducer.resolveBannerOnTaskUpdate(
                        currentBanner = current.runningTaskSummary,
                        task = task,
                        isAgentScreenVisible = isAgentScreenVisible,
                        activeConversationId = current.activeConversationId,
                        hasBackgroundWatcher = false
                    )
                    publishState(current.copy(runningTaskSummary = nextBanner))
                    refreshConversations()
                    break
                }
            }
        }
    }

    private fun startLiveTracking(task: AgentTaskDto) {
        closeForegroundHandles()
        if (task.state != "running") {
            val current = _uiState.value
            val nextBanner = AgentBannerReducer.resolveBannerOnTaskUpdate(
                currentBanner = current.runningTaskSummary,
                task = task,
                isAgentScreenVisible = isAgentScreenVisible,
                activeConversationId = current.activeConversationId,
                hasBackgroundWatcher = backgroundWatchedTaskId != null
            )
            publishState(current.copy(runningTaskSummary = nextBanner))
            return
        }
        _uiState.value = _uiState.value.copy(runningTaskSummary = buildBanner(task))
        if (task.kind == "chat" && task.messageEntry) {
            openSseForTask(task.id, task.streamAfter)
        } else {
            startPollingForTask(task)
        }
    }

    private fun openSseForTask(taskId: String, after: Int) {
        activeStream?.cancel()
        val effectiveAfter = maxOf(lastEventIdByTask[taskId] ?: 0, after)
        if (effectiveAfter > 0) {
            lastEventIdByTask[taskId] = effectiveAfter
        }
        activeStream = repo.openAgentEventStream(
            taskId = taskId,
            after = effectiveAfter,
            onEvent = { ev ->
                scope.launch {
                    if (_uiState.value.latestTask?.id != taskId) return@launch
                    val eid = ev.numericEventId
                    if (eid != null && eid > 0) {
                        val lastApplied = lastEventIdByTask[taskId] ?: 0
                        if (eid <= lastApplied) return@launch
                        lastEventIdByTask[taskId] = eid
                    }
                    when (ev) {
                        is AgentSseEvent.Reset -> {
                            clearPendingDeltas()
                            lastSyncedReplyLength = 0
                            _uiState.value = _uiState.value.copy(streamingReply = "")
                        }
                        is AgentSseEvent.Delta -> {
                            if (pendingDeltaTaskId != null && pendingDeltaTaskId != taskId) {
                                clearPendingDeltas()
                            }
                            pendingDeltaTaskId = taskId
                            val wasEmpty = pendingDeltaBuffer.isEmpty()
                            pendingDeltaBuffer.append(ev.text)
                            val now = currentEpochMillis()
                            if (wasEmpty && (now - lastDeltaFlushMs) >= 40L) {
                                // Leading-edge flush for 0 ms first-token latency
                                flushPendingDeltas(taskId)
                            } else if (deltaFlushJob?.isActive != true) {
                                // Trailing-edge batching (~25 fps) for smooth streaming
                                deltaFlushJob = scope.launch {
                                    delay(40L)
                                    flushPendingDeltas(taskId)
                                }
                            }
                        }
                        is AgentSseEvent.Context -> {
                            _uiState.value = _uiState.value.copy(
                                liveContextWindow = ev.contextWindow ?: _uiState.value.liveContextWindow,
                                liveAuxContextWindow = ev.auxiliaryContextWindow ?: _uiState.value.liveAuxContextWindow
                            )
                        }
                        is AgentSseEvent.ToolResult -> {
                            flushPendingDeltas(taskId)
                            syncSingleTask(taskId)
                        }
                        is AgentSseEvent.Status -> {
                            flushPendingDeltas(taskId)
                            if (ev.action == "general") {
                                syncSingleTask(taskId)
                            } else if (ev.action == "generate" || ev.action == "modify") {
                                activeStream?.cancel()
                                activeStream = null
                                syncSingleTask(taskId, restartTracking = true)
                            }
                        }
                        is AgentSseEvent.Done -> {
                            flushPendingDeltas(taskId)
                            if (ev.state != "running" && _uiState.value.liveSurfaceStatuses.isNotEmpty()) {
                                _uiState.value = _uiState.value.copy(liveSurfaceStatuses = emptyMap())
                            }
                        }
                        is AgentSseEvent.SurfaceStatus -> {
                            flushPendingDeltas(taskId)
                            val current = _uiState.value
                            val nextStatuses = AgentSurfaceAssembler.reduceSurfaceStatus(
                                currentStatuses = current.liveSurfaceStatuses,
                                liveSurfaces = current.liveSurfaces,
                                event = ev
                            )
                            if (nextStatuses != current.liveSurfaceStatuses) {
                                _uiState.value = current.copy(liveSurfaceStatuses = nextStatuses)
                            }
                        }
                        is AgentSseEvent.SurfaceUpdate -> {
                            flushPendingDeltas(taskId)
                            val current = _uiState.value
                            val updated = current.liveSurfaces.toMutableMap()
                            val prevId = updated[ev.surfaceId]?.get("id")?.jsonPrimitive?.intOrNull ?: -1
                            if (ev.id >= prevId) {
                                updated[ev.surfaceId] = ev.payload
                                _uiState.value = current.copy(
                                    liveSurfaces = updated,
                                    liveSurfaceStatuses = current.liveSurfaceStatuses - ev.surfaceId
                                )
                            }
                        }
                        is AgentSseEvent.Complete -> {
                            flushPendingDeltas(taskId)
                            activeStream?.cancel()
                            activeStream = null
                            if (_uiState.value.liveSurfaceStatuses.isNotEmpty()) {
                                _uiState.value = _uiState.value.copy(liveSurfaceStatuses = emptyMap())
                            }
                            syncSingleTask(taskId, forceReplyFromServer = true)
                            refreshConversations()
                        }
                    }
                }
            },
            onFailure = { _ ->
                scope.launch {
                    if (activeStream == null ||
                        _uiState.value.latestTask?.id != taskId ||
                        _uiState.value.latestTask?.state != "running"
                    ) {
                        return@launch
                    }
                    activeStream = null
                    delay(1800L)
                    if (_uiState.value.latestTask?.id != taskId) return@launch
                    syncSingleTask(taskId, restartTracking = true)
                }
            },
            onClosed = {
                scope.launch {
                    if (_uiState.value.latestTask?.id != taskId) return@launch
                    activeStream = null
                    if (_uiState.value.latestTask?.state == "running") {
                        syncSingleTask(taskId, restartTracking = true)
                    }
                }
            }
        )
    }

    private suspend fun syncSingleTask(
        taskId: String,
        restartTracking: Boolean = false,
        forceReplyFromServer: Boolean = false
    ) {
        val fetched = runCatching {
            val t = repo.getAgentTask(taskId)
            val thread = repo.getAgentConversation(taskId)
            t to thread
        }.getOrNull() ?: return

        if (_uiState.value.latestTask?.id != taskId) return
        val resolved = fetched.second.latestTask.takeIf { it.id == fetched.first.id } ?: fetched.first
        applyLoadedThread(
            task = resolved,
            thread = fetched.second,
            restoreSelections = false,
            forceReplyFromServer = forceReplyFromServer || restartTracking || resolved.state != "running"
        )
        if (restartTracking) {
            startLiveTracking(resolved)
        }
    }

    private fun startPollingForTask(initialTask: AgentTaskDto) {
        trackingJob?.cancel()
        val taskId = initialTask.id
        trackingJob = scope.launch {
            var currentTask = initialTask
            while (isActive && currentTask.state == "running") {
                delay(1800L)
                if (_uiState.value.latestTask?.id != taskId) return@launch
                val nextTask = runCatching { repo.getAgentTask(taskId) }.getOrNull() ?: continue
                if (_uiState.value.latestTask?.id != taskId) return@launch
                val changed = nextTask.updated != currentTask.updated ||
                    nextTask.stage != currentTask.stage ||
                    nextTask.state != currentTask.state ||
                    nextTask.activity?.sequence != currentTask.activity?.sequence ||
                    nextTask.activity?.attempt != currentTask.activity?.attempt ||
                    nextTask.activity?.waitingLong != currentTask.activity?.waitingLong
                if (changed) {
                    val thread = runCatching { repo.getAgentConversation(taskId) }.getOrNull()
                    val resolved = thread?.latestTask ?: nextTask
                    if (thread != null) {
                        applyLoadedThread(resolved, thread, restoreSelections = false, forceReplyFromServer = resolved.state != "running")
                    } else {
                        val current = _uiState.value
                        val nextBanner = AgentBannerReducer.resolveBannerOnTaskUpdate(
                            currentBanner = current.runningTaskSummary,
                            task = resolved,
                            isAgentScreenVisible = isAgentScreenVisible,
                            activeConversationId = current.activeConversationId,
                            hasBackgroundWatcher = backgroundWatchedTaskId != null
                        )
                        publishState(
                            current.copy(
                                latestTask = resolved,
                                runningTaskSummary = nextBanner
                            )
                        )
                    }
                    currentTask = resolved
                } else {
                    _uiState.value = _uiState.value.copy(
                        latestTask = nextTask,
                        runningTaskSummary = buildBanner(nextTask)
                    )
                }
                if (currentTask.state != "running") {
                    refreshConversations()
                    break
                }
            }
        }
    }

    private fun applyLoadedThread(
        task: AgentTaskDto,
        thread: AgentConversationDetailResponse,
        restoreSelections: Boolean,
        forceReplyFromServer: Boolean = false
    ) {
        val current = _uiState.value
        val serverReply = AgentOutputParser.replyText(task.output)
        val mergedReply = if (!forceReplyFromServer && task.state == "running" && current.latestTask?.id == task.id && current.streamingReply.length > serverReply.length) {
            current.streamingReply
        } else {
            lastSyncedReplyLength = serverReply.length
            serverReply
        }

        val ctxPrimary = listOfNotNull(task.contextWindow, thread.contextWindow).firstOrNull { it.isValid && it.scope == "conversation" }
            ?: current.liveContextWindow
        val ctxAux = listOfNotNull(task.auxiliaryContextWindow, thread.auxiliaryContextWindow).firstOrNull { it.isValid }
            ?: current.liveAuxContextWindow

        var papers = current.attachedPapers
        var annotations = current.attachedAnnotations
        var files = current.attachedFiles

        if (restoreSelections) {
            val selection = thread.materialSelection ?: task.materialSelection
            val taskPaperMap = task.papers.associateBy { it.id }
            val taskAnnMap = task.materials.filter { it.annotationId != null }.associateBy { it.annotationId!! }
            papers = selection?.papers.orEmpty().map { sel ->
                val info = taskPaperMap[sel.id]
                SelectedPaperChip(
                    paperId = sel.id,
                    title = info?.title?.ifBlank { "已选论文" } ?: "已选论文",
                    totalPages = (info?.pages?.maxOrNull() ?: sel.pages.maxOrNull() ?: 1).coerceAtLeast(1),
                    selectedPages = sel.pages
                )
            }
            annotations = selection?.annotations.orEmpty().map { sel ->
                val info = taskAnnMap[sel.id]
                SelectedAnnotationChip(
                    annotationId = sel.id,
                    paperId = info?.paperId.orEmpty(),
                    paperTitle = info?.title ?: "论文批注",
                    page = info?.page ?: 1,
                    quote = "",
                    noteText = "",
                    includeUnderstanding = sel.includeUnderstanding
                )
            }
            files = task.inputFiles
        }

        val nextBanner = AgentBannerReducer.resolveBannerOnTaskUpdate(
            currentBanner = current.runningTaskSummary,
            task = task,
            isAgentScreenVisible = isAgentScreenVisible,
            activeConversationId = thread.conversationId,
            hasBackgroundWatcher = backgroundWatchedTaskId != null
        )

        val restoredWebSearch = if (restoreSelections) {
            if (current.webSearchAvailable) webSearchByConversation[thread.conversationId] ?: false else false
        } else {
            current.webSearchEnabled
        }

        val isDifferentTask = current.latestTask?.id != null && current.latestTask.id != task.id
        val persistedSurfaceIds = (task.output?.get("a2ui_surfaces") as? JsonArray)
            ?.mapNotNull { el ->
                val obj = el as? JsonObject ?: return@mapNotNull null
                obj["surfaceId"]?.jsonPrimitive?.contentOrNull
                    ?: obj["surface_id"]?.jsonPrimitive?.contentOrNull
            }
            ?.toSet()
            .orEmpty()
        val nextLiveSurfaces = if (isDifferentTask) emptyMap() else current.liveSurfaces
        val nextLiveSurfaceStatuses = if (task.state != "running" || isDifferentTask) {
            emptyMap()
        } else {
            current.liveSurfaceStatuses.filterKeys { it !in persistedSurfaceIds && it !in nextLiveSurfaces }
        }
        if (task.state == "running" && task.streamAfter > (lastEventIdByTask[task.id] ?: 0)) {
            lastEventIdByTask[task.id] = task.streamAfter
        }

        publishState(
            current.copy(
                activeConversationId = thread.conversationId,
                isLoadingThread = false,
                thread = thread,
                latestTask = task,
                streamingReply = mergedReply,
                liveContextWindow = ctxPrimary,
                liveAuxContextWindow = ctxAux,
                attachedPapers = papers,
                attachedAnnotations = annotations,
                attachedFiles = files,
                webSearchEnabled = restoredWebSearch,
                attachedUiContext = if (restoreSelections) null else current.attachedUiContext,
                liveSurfaces = nextLiveSurfaces,
                liveSurfaceStatuses = nextLiveSurfaceStatuses,
                runningTaskSummary = nextBanner
            )
        )
    }

    private fun publishState(nextState: AgentUiState) {
        val prevBanner = _uiState.value.runningTaskSummary
        _uiState.value = nextState
        val nextBanner = nextState.runningTaskSummary
        if (nextBanner != null &&
            (nextBanner.isCompleted || nextBanner.isFailed) &&
            prevBanner?.taskId == nextBanner.taskId &&
            prevBanner.isRunning
        ) {
            val key = "${nextBanner.taskId}:${nextBanner.status}"
            if (lastNotifiedBannerKey != key) {
                lastNotifiedBannerKey = key
                onBackgroundTaskFinished(nextBanner)
            }
        }
    }

    private fun buildBanner(task: AgentTaskDto): RunningAgentBanner? =
        AgentBannerReducer.buildBanner(task, previous = _uiState.value.runningTaskSummary)
}
