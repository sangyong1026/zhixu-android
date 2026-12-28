package site.sangyong.zhixu.ios

import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.ReadingStateDto
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.model.StartSpeakerResponse
import site.sangyong.zhixu.data.model.researchLayoutDisplayName
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.data.repository.PreparedUploadFile
import site.sangyong.zhixu.ui.account.AccountController
import site.sangyong.zhixu.ui.account.AccountUiState
import site.sangyong.zhixu.ui.agent.AgentPageRangeParser
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.agent.AgentUiState
import site.sangyong.zhixu.ui.home.HomeController
import site.sangyong.zhixu.ui.home.HomeUiState
import site.sangyong.zhixu.ui.library.LibraryController
import site.sangyong.zhixu.ui.library.LibraryUiState
import site.sangyong.zhixu.ui.login.LoginController
import site.sangyong.zhixu.ui.login.LoginUiState
import site.sangyong.zhixu.ui.paper.ReadingContractUtils
import site.sangyong.zhixu.ui.speaker.SpeakerController
import site.sangyong.zhixu.ui.speaker.SpeakerHtmlSanitizer
import site.sangyong.zhixu.ui.speaker.SpeakerState

data class IosDeckPdfNote(
    val key: String,
    val name: String,
    val pages: Int?,
    val localPath: String?,
    val directUrl: String?
)

data class IosDeckHtmlNote(
    val key: String,
    val name: String,
    val format: String,
    val localPath: String
)

data class IosDeckNotesBundle(
    val slides: List<SpeakerSlide>,
    val pdfNotes: List<IosDeckPdfNote>,
    val htmlNotes: List<IosDeckHtmlNote>
)

data class IosNormRect(
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
)

data class IosCachedFileItem(
    val path: String,
    val name: String,
    val group: String, // "offline" | "speaker" | "other"
    val categoryLabel: String,
    val sizeBytes: Long
)

data class IosStorageStats(
    val totalBytes: Long,
    val offlineBytes: Long,
    val offlineCount: Int,
    val speakerBytes: Long,
    val speakerCount: Int,
    val otherBytes: Long,
    val otherCount: Int,
    val files: List<IosCachedFileItem>
)

data class IosUploadAuthSnapshot(
    val baseUrl: String,
    val origin: String,
    val csrfToken: String,
    val cookieHeader: String
)

data class IosPresentationItem(
    val id: String,
    val targetId: String,
    val kind: String, // "published" | "draft"
    val title: String,
    val topic: String,
    val date: String,
    val statusLabel: String,
    val coverUrl: String,
    val previewUrl: String,
    val presentationUrl: String = "",
    val pdfExportable: Boolean,
    val notesPdfUrl: String? = null,
    val attachments: List<MaterialAttachmentDto> = emptyList(),
    val paperPaths: Set<String> = emptySet(),
    val liveSession: ActiveSpeakerSession? = null
)

data class IosPresentationsState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val canImportPresentation: Boolean = false,
    val items: List<IosPresentationItem> = emptyList(),
    val error: String? = null
)

data class IosLocalUploadItem(
    val localPath: String,
    val displayName: String,
    val mimeType: String?
)

class IosSpeakerSessionBridge(
    sid: String,
    gateway: ZhixuIosGateway
) {
    private val uncaughtHandler = CoroutineExceptionHandler { _, _ -> }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaughtHandler)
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
    private val uncaughtHandler = CoroutineExceptionHandler { _, _ -> }
    private val mainScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + uncaughtHandler)

    val gateway = ZhixuIosGateway()
    val loginController = LoginController(repo = gateway, scope = mainScope)
    val homeController = HomeController(repo = gateway, scope = mainScope, autoRefresh = false)
    val libraryController = LibraryController(repo = gateway, scope = mainScope, autoRefresh = false)
    val accountController = AccountController(repo = gateway, scope = mainScope)
    val agentCoordinator = AgentSessionCoordinator(repo = gateway, scope = mainScope)

    private val _presentationsState = MutableStateFlow(IosPresentationsState())
    val presentationsState: StateFlow<IosPresentationsState> = _presentationsState.asStateFlow()
    private var lastPresentationsRefreshMs: Long = 0L

    fun hasCachedSession(): Boolean = gateway.hasCachedSession()

    fun hydrateCachedHomeAndLibrary() {
        homeController.hydrateFromCache()
        libraryController.hydrateFromCache()
    }

    fun refreshPresentationsIfStale(minIntervalMs: Long = 10_000L) {
        val now = currentEpochMillis()
        if (lastPresentationsRefreshMs > 0L && (now - lastPresentationsRefreshMs) < minIntervalMs) {
            return
        }
        refreshPresentations(initial = _presentationsState.value.items.isEmpty())
    }

    fun verifySessionAsync(onResult: (Boolean?) -> Unit) {
        mainScope.launch {
            val authed = runCatching { gateway.checkSession().authenticated }.getOrNull()
            if (authed == true) {
                homeController.refresh(initial = false)
                libraryController.refresh(initial = false)
                accountController.refresh()
                refreshPresentations(initial = _presentationsState.value.items.isEmpty())
                agentCoordinator.bootstrapIfNeeded(forceSessionRefresh = false)
            }
            onResult(authed)
        }
    }

    fun checkSessionAsync(onResult: (Boolean) -> Unit) {
        verifySessionAsync { authed ->
            onResult(authed == true)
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
                val (sessions, mats, studio) = coroutineScope {
                    val activeDef = async { runCatching { gateway.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                    val matsDef = async { gateway.getMaterials() }
                    val studioDef = async { gateway.getStudioIfAllowed() }
                    Triple(activeDef.await(), matsDef.await(), studioDef.await())
                }

                val sessionByTarget = sessions.associateBy { "${it.kind}:${it.target}" }
                val matById = mats.associateBy { it.id }
                val cards = mutableListOf<IosPresentationItem>()
                val seenMatIds = mutableSetOf<String>()

                studio?.items?.forEach { s ->
                    if (s.kind == "published") seenMatIds.add(s.id)
                    if (s.materialId.isNotEmpty()) seenMatIds.add(s.materialId)
                    val matchingMat = matById[s.materialId]
                    val rawCover = s.thumbnailUrl?.takeIf { it.isNotBlank() } ?: matchingMat?.coverUrl.orEmpty()
                    val resolvedCover = if (rawCover.isNotBlank()) gateway.client.resolveUrl(rawCover) else ""
                    val targetUrl = when {
                        s.kind == "published" && !s.publishedUrl.isNullOrBlank() -> gateway.client.resolveUrl(s.publishedUrl)
                        s.kind == "published" && !matchingMat?.url.isNullOrBlank() -> gateway.client.resolveUrl(matchingMat!!.url)
                        s.kind == "draft" -> "$origin/api/editor/decks/${s.id}/preview"
                        else -> "$origin/materials/${s.id}/"
                    }
                    val resolvedPresentationUrl = s.presentationUrl
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gateway.client.resolveUrl(it) }
                        .orEmpty()
                    val status = if (s.kind == "draft") {
                        if (s.hasPublished || s.hasUnpublishedChanges) "草稿（有未发布更新）" else "草稿"
                    } else {
                        "已发布"
                    }
                    cards.add(
                        IosPresentationItem(
                            id = "${s.kind}:${s.id}",
                            targetId = s.id,
                            kind = s.kind,
                            title = s.title.ifBlank { "未命名演示" },
                            topic = s.topic.ifBlank { "未分类" },
                            date = matchingMat?.date.orEmpty(),
                            statusLabel = status,
                            coverUrl = resolvedCover,
                            previewUrl = targetUrl,
                            presentationUrl = resolvedPresentationUrl,
                            pdfExportable = s.pdfExportable,
                            notesPdfUrl = matchingMat?.notesUrl?.takeIf { it.lowercase().endsWith(".pdf") },
                            attachments = matchingMat?.attachments.orEmpty(),
                            paperPaths = matchingMat?.papers?.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }?.toSet().orEmpty(),
                            liveSession = sessionByTarget["${s.kind}:${s.id}"]
                        )
                    )
                }

                mats.forEach { m ->
                    if (m.id in seenMatIds) return@forEach
                    val resolvedCover = if (m.coverUrl.isNotBlank()) gateway.client.resolveUrl(m.coverUrl) else ""
                    val targetUrl = if (m.url.isNotBlank()) gateway.client.resolveUrl(m.url) else "$origin/materials/${m.id}/"
                    val resolvedPresentationUrl = m.presentationUrl
                        ?.takeIf { it.isNotBlank() }
                        ?.let { gateway.client.resolveUrl(it) }
                        .orEmpty()
                    cards.add(
                        IosPresentationItem(
                            id = "published:${m.id}",
                            targetId = m.id,
                            kind = "published",
                            title = m.title.ifBlank { "未命名演示" },
                            topic = m.topic.ifBlank { "未分类" },
                            date = m.date,
                            statusLabel = "已发布",
                            coverUrl = resolvedCover,
                            previewUrl = targetUrl,
                            presentationUrl = resolvedPresentationUrl,
                            pdfExportable = m.pdfExportable,
                            notesPdfUrl = m.notesUrl.takeIf { it.lowercase().endsWith(".pdf") },
                            attachments = m.attachments,
                            paperPaths = m.papers.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }.toSet(),
                            liveSession = sessionByTarget["published:${m.id}"]
                        )
                    )
                }
                cards.sortedByDescending { it.liveSession != null } to (studio != null)
            }.onSuccess { (cards, canImport) ->
                lastPresentationsRefreshMs = currentEpochMillis()
                _presentationsState.value = IosPresentationsState(
                    isLoading = false,
                    isRefreshing = false,
                    canImportPresentation = canImport,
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

    fun resolvePresentationPreviewAsync(
        item: IosPresentationItem,
        onReady: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                val rawUrl = when {
                    item.presentationUrl.isNotBlank() -> item.presentationUrl
                    item.kind == "draft" -> gateway.createDraftPreview(item.targetId).url
                    else -> item.previewUrl
                }
                if (rawUrl.isBlank()) throw IllegalStateException("该演示文稿暂不支持实时预览。")
                gateway.client.resolveUrl(rawUrl)
            }.onSuccess(onReady).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun createEmptyDraftAsync(
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.createEmptyDraft().id
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun loadUploadAuthSnapshotAsync(
        onSuccess: (IosUploadAuthSnapshot) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.buildUploadAuthSnapshot()
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun startSpeakerSessionAsync(
        kind: String,
        targetId: String,
        onSuccess: (StartSpeakerResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.startSpeakerSession(kind, targetId)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun resolveUrl(pathOrUrl: String): String = gateway.client.resolveUrl(pathOrUrl)

    fun formatUploadHttpError(statusCode: Int, rawBody: String): String =
        gateway.client.parseErrorMessageFromBody(statusCode, rawBody)

    fun loadAuthImagePathAsync(
        rawUrl: String,
        onSuccess: (String) -> Unit,
        onError: () -> Unit
    ) {
        if (rawUrl.isBlank()) {
            onError()
            return
        }
        mainScope.launch {
            runCatching {
                gateway.ensureAuthImageCachedPath(rawUrl)
            }.onSuccess(onSuccess).onFailure {
                onError()
            }
        }
    }

    fun loadSessionCookiesAsync(onResult: (List<IosCookieSnapshot>) -> Unit) {
        mainScope.launch {
            val list = runCatching { gateway.snapshotSessionCookies() }.getOrDefault(emptyList())
            onResult(list)
        }
    }

    fun loadAttachmentOverviewAsync(
        onSuccess: (ReadingOverviewResponse) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching { gateway.getReadingOverview() }
                .onSuccess(onSuccess)
                .onFailure { err -> onError(gateway.formatError(err)) }
        }
    }

    fun attachPaperWhole(paper: PaperDto) {
        agentCoordinator.updatePaperPages(
            paperId = paper.id,
            title = paper.title,
            totalPages = paper.pages,
            pages = emptyList()
        )
    }

    fun applyPaperPageRange(paper: PaperDto, rangeText: String): String? {
        val parsed = AgentPageRangeParser.parse(rangeText, paper.pages)
        return parsed.fold(
            onSuccess = { pages ->
                agentCoordinator.updatePaperPages(
                    paperId = paper.id,
                    title = paper.title,
                    totalPages = paper.pages,
                    pages = pages
                )
                null
            },
            onFailure = { err ->
                err.message ?: "页码格式不正确，例如：1-3, 5, 8-10"
            }
        )
    }

    fun formatPaperPages(pages: List<Int>): String = AgentPageRangeParser.format(pages)

    fun layoutDisplayName(layout: String): String = researchLayoutDisplayName(layout)

    fun formatFileBytes(bytes: Long): String {
        val safe = bytes.coerceAtLeast(0L)
        return when {
            safe < 1024L -> "$safe B"
            safe < 1024L * 1024L -> "${(safe * 10L / 1024L) / 10.0} KB"
            else -> "${(safe * 10L / (1024L * 1024L)) / 10.0} MB"
        }
    }

    fun uploadAgentAttachmentFromPath(
        localPath: String,
        displayName: String,
        mimeType: String?
    ) {
        uploadAgentAttachmentsFromPaths(
            listOf(IosLocalUploadItem(localPath = localPath, displayName = displayName, mimeType = mimeType))
        )
    }

    fun uploadAgentAttachmentsFromPaths(items: List<IosLocalUploadItem>) {
        if (items.isEmpty()) return
        agentCoordinator.uploadAndAttachPrepared(
            itemCount = items.size,
            startNewIfBusy = false,
            prepareAt = { idx ->
                val it = items[idx]
                PreparedUploadFile(
                    localPath = it.localPath,
                    displayName = it.displayName,
                    mimeType = it.mimeType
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

    fun currentAppSettings(): AppSettings = gateway.appSettingsStateFlow.value

    fun observeAppSettings(onChange: (AppSettings) -> Unit): CancellableStream =
        observeFlow(mainScope, gateway.appSettingsStateFlow, onChange)

    fun setThemeMode(mode: AppThemeMode) {
        gateway.setThemeMode(mode)
    }

    fun setDarkTheme(enabled: Boolean) {
        gateway.setDarkTheme(enabled)
    }

    fun setPdfPagingMode(mode: PdfPagingMode) {
        gateway.setPdfPagingMode(mode)
    }

    fun setPdfColorFilterMode(mode: PdfColorFilterMode) {
        gateway.setPdfColorFilterMode(mode)
    }

    fun setDefaultHighlightColor(color: String) {
        gateway.setDefaultHighlightColor(color)
    }

    fun setKeepScreenOn(enabled: Boolean) {
        gateway.setKeepScreenOn(enabled)
    }

    fun setSpeakerAutoCollapse(enabled: Boolean) {
        gateway.setSpeakerAutoCollapse(enabled)
    }

    fun adjustBuiltinFont(deltaSp: Float) {
        val next = (gateway.appSettingsStateFlow.value.builtinFontSp + deltaSp).coerceIn(15f, 26f)
        mainScope.launch {
            gateway.setBuiltinFontSp(next)
        }
    }

    fun setNotifyAgentResult(enabled: Boolean) {
        gateway.setNotifyAgentResult(enabled)
    }

    fun setNotifySpeakerLive(enabled: Boolean) {
        gateway.setNotifySpeakerLive(enabled)
    }

    fun loadDismissedUnmappedCountAsync(onResult: (Int) -> Unit) {
        mainScope.launch {
            val count = runCatching { gateway.getDismissedUnmappedIds().size }.getOrDefault(0)
            onResult(count)
        }
    }

    fun clearDismissedUnmappedNoticesAsync(onDone: () -> Unit) {
        mainScope.launch {
            gateway.clearDismissedUnmappedIds()
            onDone()
        }
    }

    private fun buildPaperTitleMap(): Map<String, String> =
        libraryController.uiState.value.allPapers.associate { row ->
            val safeKey = row.paper.id.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "item" }
            safeKey to row.paper.title
        }

    fun loadStorageStatsAsync(onResult: (IosStorageStats) -> Unit) {
        mainScope.launch {
            val stats = gateway.collectStorageStats(buildPaperTitleMap())
            onResult(stats)
        }
    }

    fun deleteCachedPathsAsync(paths: List<String>, onDone: (IosStorageStats) -> Unit) {
        mainScope.launch {
            gateway.deleteCachedPaths(paths)
            libraryController.refresh(initial = false)
            homeController.refresh(initial = false)
            onDone(gateway.collectStorageStats(buildPaperTitleMap()))
        }
    }

    fun clearCacheGroupAsync(group: String, onDone: (IosStorageStats) -> Unit) {
        mainScope.launch {
            gateway.clearCacheGroup(group)
            libraryController.refresh(initial = false)
            homeController.refresh(initial = false)
            onDone(gateway.collectStorageStats(buildPaperTitleMap()))
        }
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

    fun observeAgentChromeState(onChange: (AgentUiState) -> Unit): CancellableStream =
        observeFlowAny(
            mainScope,
            agentCoordinator.uiState
                .map {
                    it.copy(
                        composerText = "",
                        streamingReply = "",
                        liveSurfaces = emptyMap(),
                        liveSurfaceStatuses = emptyMap()
                    )
                }
                .distinctUntilChanged(),
            onChange
        )

    fun observePresentationsState(onChange: (IosPresentationsState) -> Unit): CancellableStream =
        observeFlow(mainScope, presentationsState, onChange)

    fun createSpeakerSessionBridge(sid: String): IosSpeakerSessionBridge =
        IosSpeakerSessionBridge(sid = sid, gateway = gateway)

    fun prepareSpeakerHtml(rawHtml: String, isDark: Boolean): String =
        SpeakerHtmlSanitizer.prepareDocumentHtml(rawHtml, isDark)

    fun buildSpeakerAnchorScrollJs(anchorId: String): String =
        SpeakerHtmlSanitizer.buildAnchorScrollJs(anchorId)

    fun buildSpeakerScrollTopJs(): String =
        SpeakerHtmlSanitizer.buildScrollTopJs()

    fun loadDeckSpeakerNotesAsync(
        item: IosPresentationItem,
        onSuccess: (IosDeckNotesBundle) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.loadDeckSpeakerNotes(
                    kind = item.kind,
                    targetId = item.targetId,
                    attachments = item.attachments,
                    paperPaths = item.paperPaths,
                    notesPdfUrl = item.notesPdfUrl
                )
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun ensureDeckPdfNotePathAsync(
        pdfNote: IosDeckPdfNote,
        onSuccess: (String) -> Unit,
        onError: (String) -> Unit
    ) {
        val existing = pdfNote.localPath
        if (!existing.isNullOrBlank()) {
            onSuccess(existing)
            return
        }
        val url = pdfNote.directUrl
        if (url.isNullOrBlank()) {
            onError("找不到讲稿 PDF 地址。")
            return
        }
        mainScope.launch {
            runCatching {
                gateway.downloadCachedFileToDir(
                    subDir = "deck_notes",
                    cacheKey = pdfNote.key,
                    ext = "pdf",
                    url = url
                )
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun buildDeckNotesMarkdown(title: String, slides: List<SpeakerSlide>): String = buildString {
        appendLine("# ${title.ifBlank { "未命名演示" }} · 讲稿")
        appendLine()
        appendLine("> 共 ${slides.size} 页 · 导出自知序")
        appendLine()
        slides.forEachIndexed { index, slide ->
            val slideTitle = slide.title.ifBlank { "第 ${index + 1} 页" }
            appendLine("## ${index + 1}. $slideTitle")
            appendLine()
            val body = slide.notes.trim()
            appendLine(if (body.isNotEmpty()) body else "_本页暂无讲稿_")
            appendLine()
        }
    }.trimEnd()

    fun loadPaperAnnotationsAsync(
        paperId: String,
        onSuccess: (List<PaperAnnotationDto>) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.client.getPaperAnnotations(paperId)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun addPaperAnnotationAsync(
        paperId: String,
        page: Int,
        color: String,
        quote: String,
        noteText: String,
        rects: List<IosNormRect>,
        onSuccess: (PaperAnnotationDto) -> Unit,
        onError: (String) -> Unit
    ) {
        val normalizedRects = rects.map { listOf(it.x, it.y, it.w, it.h) }
        val effectiveText = noteText.trim().ifEmpty { if (normalizedRects.isNotEmpty()) "高亮" else "" }
        val req = SaveAnnotationRequest(
            page = page.coerceAtLeast(1),
            text = effectiveText,
            color = color.ifBlank { "yellow" },
            quote = quote.trim(),
            rects = normalizedRects
        )
        mainScope.launch {
            runCatching {
                gateway.client.addPaperAnnotation(paperId, req)
            }.onSuccess { created ->
                homeController.refresh(initial = false)
                onSuccess(created)
            }.onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun updatePaperAnnotationAsync(
        paperId: String,
        annotationId: String,
        page: Int,
        color: String,
        quote: String,
        noteText: String,
        rects: List<IosNormRect>,
        boxRect: IosNormRect?,
        onSuccess: (PaperAnnotationDto) -> Unit,
        onError: (String) -> Unit
    ) {
        val normalizedRects = rects.map { listOf(it.x, it.y, it.w, it.h) }
        val effectiveText = noteText.trim().ifEmpty { if (normalizedRects.isNotEmpty()) "高亮" else "" }
        val req = SaveAnnotationRequest(
            page = page.coerceAtLeast(1),
            text = effectiveText,
            rect = boxRect?.let { listOf(it.x, it.y, it.w, it.h) },
            color = color.ifBlank { "yellow" },
            quote = quote.trim(),
            rects = normalizedRects
        )
        mainScope.launch {
            runCatching {
                gateway.client.updatePaperAnnotation(paperId, annotationId, req)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun deletePaperAnnotationAsync(
        paperId: String,
        annotationId: String,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.client.deletePaperAnnotation(paperId, annotationId)
            }.onSuccess {
                homeController.refresh(initial = false)
                onSuccess()
            }.onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun loadPaperReadingStateAsync(
        paperId: String,
        onSuccess: (ReadingStateDto) -> Unit,
        onError: (String) -> Unit
    ) {
        mainScope.launch {
            runCatching {
                gateway.client.getReadingState(paperId)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun savePaperReadingPageAsync(
        paperId: String,
        page: Int,
        observed: Double,
        onSuccess: (ReadingStateDto) -> Unit,
        onError: (String) -> Unit
    ) {
        val req = SaveReadingRequest(
            page = page.coerceAtLeast(1),
            zoom = "fit",
            observed = observed
        )
        mainScope.launch {
            runCatching {
                gateway.client.saveReadingState(paperId, req)
            }.onSuccess(onSuccess).onFailure { err ->
                onError(gateway.formatError(err))
            }
        }
    }

    fun buildAnnotationsMarkdown(
        paperTitle: String,
        totalPages: Int,
        annotations: List<PaperAnnotationDto>
    ): String = ReadingContractUtils.buildAnnotationsMarkdown(paperTitle, totalPages, annotations)
}

private fun <T> observeFlow(
    scope: CoroutineScope,
    flow: StateFlow<T>,
    onChange: (T) -> Unit
): CancellableStream = observeFlowAny(scope, flow, onChange)

private fun <T> observeFlowAny(
    scope: CoroutineScope,
    flow: Flow<T>,
    onChange: (T) -> Unit
): CancellableStream {
    val job = scope.launch {
        flow.collect { value ->
            onChange(value)
        }
    }
    return CancellableStream { job.cancel() }
}
