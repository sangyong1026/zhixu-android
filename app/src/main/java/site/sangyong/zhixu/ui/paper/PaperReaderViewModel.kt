package site.sangyong.zhixu.ui.paper

import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.data.pdf.PdfBoxTextExtractor
import site.sangyong.zhixu.data.pdf.PdfOutlineEntry
import site.sangyong.zhixu.data.pdf.PdfSearchHit
import site.sangyong.zhixu.data.pdf.PdfWordBox
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File
import kotlin.math.abs

enum class AnnotationComposerMode {
    HIGHLIGHT, RECT_BOX, PAGE_NOTE
}

data class PaperReaderUiState(
    val paperId: String,
    val title: String,
    val totalPages: Int,
    val currentPage: Int = 1,
    val programmaticPageNonce: Int = 0,
    val scrollFraction: Double = 0.0,
    val bookmarked: Boolean = false,
    val isOffline: Boolean = false,
    val localPdfPath: String? = null,
    val isLoading: Boolean = true,
    val isDownloadingOffline: Boolean = false,
    val annotations: List<PaperAnnotationDto> = emptyList(),
    val pageWordsByPage: Map<Int, List<PdfWordBox>> = emptyMap(),
    val isExtractingText: Boolean = false,
    val outline: List<PdfOutlineEntry> = emptyList(),
    val isOutlineLoading: Boolean = false,
    val searchQuery: String = "",
    val searchHits: List<PdfSearchHit> = emptyList(),
    val isSearching: Boolean = false,
    val activeSearchHitIndex: Int = -1,
    val currentPageSearchRects: List<List<Float>> = emptyList(),
    val selectionPage: Int? = null,
    val selectionAnchorIdx: Int? = null,
    val selectionEndIdx: Int? = null,
    val isBoxMarkMode: Boolean = false,
    val pendingBoxRect: List<Float>? = null,
    val selectedAnnotation: PaperAnnotationDto? = null,
    val syncStatusText: String = "",
    val toastMessage: String? = null,
    val error: String? = null
) {
    val pageWords: List<PdfWordBox>
        get() = pageWordsByPage[currentPage].orEmpty()

    val hasActiveSelection: Boolean
        get() = selectionPage != null && selectionAnchorIdx != null

    val currentPageAnnotations: List<PaperAnnotationDto>
        get() = annotations.filter { it.page == currentPage }
}

class PaperReaderViewModel(
    private val paperId: String,
    private val initialTitle: String,
    private val initialPages: Int,
    private val fileUrl: String,
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        PaperReaderUiState(
            paperId = paperId,
            title = initialTitle,
            totalPages = initialPages.coerceAtLeast(1)
        )
    )
    val uiState: StateFlow<PaperReaderUiState> = _uiState.asStateFlow()

    val appSettings: StateFlow<AppSettings> = repo.prefs.appSettingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = AppSettings()
    )

    private var saveJob: Job? = null
    private var extractWordsJob: Job? = null
    private var prefetchNextWordsJob: Job? = null
    private var searchJob: Job? = null
    private var toastJob: Job? = null
    private var currentZoomBucket: String = "fit"
    private val usesJetpackPdfView: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    init {
        loadPaper()
    }

    private fun loadPaper() {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isLoading = true, error = null)
            try {
                // Truly fetch reading position, annotations, and PDF file in parallel
                val (readingState, annotations, filePair) = coroutineScope {
                    val stateDef = async { runCatching { repo.getReadingState(paperId) }.getOrNull() }
                    val annDef = async { runCatching { repo.getPaperAnnotations(paperId) }.getOrDefault(emptyList()) }
                    val fileDef = async { repo.getPaperFile(paperId, fileUrl) }
                    Triple(stateDef.await(), annDef.await(), fileDef.await())
                }
                val (pdfFile, offline) = filePair

                val page = (readingState?.page ?: 1).coerceIn(1, _uiState.value.totalPages)
                currentZoomBucket = readingState?.zoom ?: "fit"

                _uiState.value = _uiState.value.copy(
                    currentPage = page,
                    scrollFraction = readingState?.scroll ?: 0.0,
                    bookmarked = readingState?.bookmarked ?: false,
                    isOffline = offline,
                    localPdfPath = pdfFile.absolutePath,
                    annotations = annotations,
                    isLoading = false,
                    syncStatusText = if (offline) "已离线 · 进度已同步" else "进度云端同步中"
                )
                if (!usesJetpackPdfView || _uiState.value.searchQuery.isNotBlank()) {
                    extractWordsForPage(pdfFile, page)
                }
                loadOutline(pdfFile)
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    error = repo.network.formatThrowable(t)
                )
            }
        }
    }

    private fun loadOutline(pdfFile: File) {
        viewModelScope.launch {
            if (usesJetpackPdfView) {
                delay(400L)
            }
            _uiState.value = _uiState.value.copy(isOutlineLoading = true)
            val entries = PdfBoxTextExtractor.extractOutline(pdfFile)
            _uiState.value = _uiState.value.copy(outline = entries, isOutlineLoading = false)
        }
    }

    private fun putCachedPageWords(page: Int, words: List<PdfWordBox>) {
        val prev = _uiState.value.pageWordsByPage
        val updated = LinkedHashMap<Int, List<PdfWordBox>>(prev.size + 1)
        prev.forEach { (k, v) -> if (k != page) updated[k] = v }
        updated[page] = words
        while (updated.size > 12) {
            val evictKey = updated.keys.firstOrNull { it != page && it != _uiState.value.selectionPage }
                ?: updated.keys.first()
            updated.remove(evictKey)
        }
        _uiState.value = _uiState.value.copy(pageWordsByPage = updated)
    }

    private fun extractWordsForPage(pdfFile: File, page: Int, debounceMs: Long = 0L) {
        extractWordsJob?.cancel()
        prefetchNextWordsJob?.cancel()
        val cached = _uiState.value.pageWordsByPage[page]
        if (cached != null) {
            val query = _uiState.value.searchQuery
            val matchRects = if (query.isNotBlank()) PdfBoxTextExtractor.findSearchMatchRects(cached, query) else emptyList()
            _uiState.value = _uiState.value.copy(
                currentPageSearchRects = matchRects,
                isExtractingText = false
            )
            prefetchNextPageWords(pdfFile, page + 1)
            return
        }
        extractWordsJob = viewModelScope.launch {
            if (debounceMs > 0L) delay(debounceMs)
            val existing = _uiState.value.pageWordsByPage[page]
            if (existing != null) {
                if (_uiState.value.currentPage == page) {
                    val query = _uiState.value.searchQuery
                    val matchRects = if (query.isNotBlank()) PdfBoxTextExtractor.findSearchMatchRects(existing, query) else emptyList()
                    _uiState.value = _uiState.value.copy(
                        currentPageSearchRects = matchRects,
                        isExtractingText = false
                    )
                }
                prefetchNextPageWords(pdfFile, page + 1)
                return@launch
            }
            _uiState.value = _uiState.value.copy(
                isExtractingText = true,
                currentPageSearchRects = emptyList()
            )
            val words = PdfBoxTextExtractor.extractPageWords(pdfFile, page)
            putCachedPageWords(page, words)
            if (_uiState.value.currentPage == page) {
                val query = _uiState.value.searchQuery
                val matchRects = if (query.isNotBlank()) PdfBoxTextExtractor.findSearchMatchRects(words, query) else emptyList()
                _uiState.value = _uiState.value.copy(
                    currentPageSearchRects = matchRects,
                    isExtractingText = false
                )
            }
            prefetchNextPageWords(pdfFile, page + 1)
        }
    }

    private fun prefetchNextPageWords(pdfFile: File, nextPage: Int) {
        val total = _uiState.value.totalPages
        if (nextPage !in 1..total || _uiState.value.pageWordsByPage.containsKey(nextPage)) return
        prefetchNextWordsJob = viewModelScope.launch {
            delay(250L)
            if (!_uiState.value.pageWordsByPage.containsKey(nextPage)) {
                val words = PdfBoxTextExtractor.extractPageWords(pdfFile, nextPage)
                putCachedPageWords(nextPage, words)
            }
        }
    }

    fun updateSearchQuery(query: String) {
        searchJob?.cancel()
        val trimmed = query.trim()
        val currentRects = if (trimmed.isNotEmpty() && _uiState.value.pageWords.isNotEmpty()) {
            PdfBoxTextExtractor.findSearchMatchRects(_uiState.value.pageWords, trimmed)
        } else {
            emptyList()
        }
        _uiState.value = _uiState.value.copy(
            searchQuery = query,
            currentPageSearchRects = currentRects,
            isSearching = trimmed.isNotEmpty(),
            searchHits = if (trimmed.isEmpty()) emptyList() else _uiState.value.searchHits,
            activeSearchHitIndex = if (trimmed.isEmpty()) -1 else _uiState.value.activeSearchHitIndex
        )
        if (trimmed.isEmpty()) return
        val pdfPath = _uiState.value.localPdfPath ?: return
        searchJob = viewModelScope.launch {
            delay(280L)
            val hits = PdfBoxTextExtractor.searchDocument(File(pdfPath), trimmed)
            val activeIdx = hits.indexOfFirst { it.page == _uiState.value.currentPage }
                .takeIf { it >= 0 }
                ?: if (hits.isNotEmpty()) 0 else -1
            _uiState.value = _uiState.value.copy(
                searchHits = hits,
                isSearching = false,
                activeSearchHitIndex = activeIdx
            )
            if (activeIdx in hits.indices && hits[activeIdx].page != _uiState.value.currentPage) {
                goToPage(hits[activeIdx].page)
            }
        }
    }

    fun jumpToSearchHit(index: Int) {
        val hits = _uiState.value.searchHits
        if (index !in hits.indices) return
        _uiState.value = _uiState.value.copy(activeSearchHitIndex = index)
        goToPage(hits[index].page)
    }

    fun nextSearchHit() {
        val hits = _uiState.value.searchHits
        if (hits.isEmpty()) return
        val next = (_uiState.value.activeSearchHitIndex + 1).mod(hits.size)
        jumpToSearchHit(next)
    }

    fun prevSearchHit() {
        val hits = _uiState.value.searchHits
        if (hits.isEmpty()) return
        val cur = _uiState.value.activeSearchHitIndex
        val prev = if (cur <= 0) hits.lastIndex else cur - 1
        jumpToSearchHit(prev)
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.value = _uiState.value.copy(
            searchQuery = "",
            searchHits = emptyList(),
            isSearching = false,
            activeSearchHitIndex = -1,
            currentPageSearchRects = emptyList()
        )
    }

    fun goToPage(page: Int) {
        val clamped = page.coerceIn(1, _uiState.value.totalPages)
        if (clamped == _uiState.value.currentPage) {
            _uiState.value = _uiState.value.copy(programmaticPageNonce = _uiState.value.programmaticPageNonce + 1)
            return
        }
        _uiState.value = _uiState.value.copy(
            currentPage = clamped,
            scrollFraction = 0.0,
            programmaticPageNonce = _uiState.value.programmaticPageNonce + 1,
            selectionPage = null,
            selectionAnchorIdx = null,
            selectionEndIdx = null,
            pendingBoxRect = null,
            selectedAnnotation = null
        )
        if (!usesJetpackPdfView || _uiState.value.searchQuery.isNotBlank()) {
            _uiState.value.localPdfPath?.let { path ->
                extractWordsForPage(File(path), clamped, debounceMs = 0L)
            }
        }
        scheduleProgressSync()
    }

    fun onVisiblePageChanged(page: Int) {
        val clamped = page.coerceIn(1, _uiState.value.totalPages)
        if (clamped == _uiState.value.currentPage) return
        val curSelPage = _uiState.value.selectionPage
        val keepSelection = curSelPage != null && abs(clamped - curSelPage) <= 1
        _uiState.value = _uiState.value.copy(
            currentPage = clamped,
            scrollFraction = 0.0,
            selectionPage = if (keepSelection) curSelPage else null,
            selectionAnchorIdx = if (keepSelection) _uiState.value.selectionAnchorIdx else null,
            selectionEndIdx = if (keepSelection) _uiState.value.selectionEndIdx else null,
            pendingBoxRect = null,
            selectedAnnotation = null
        )
        if (!usesJetpackPdfView || _uiState.value.searchQuery.isNotBlank()) {
            _uiState.value.localPdfPath?.let { path ->
                extractWordsForPage(File(path), clamped, debounceMs = 180L)
            }
        }
        scheduleProgressSync()
    }

    fun onZoomChanged(zoomScale: Float) {
        val nextBucket = ReadingContractUtils.quantizeZoom(zoomScale, isFitWidth = zoomScale in 0.96f..1.05f)
        if (nextBucket != currentZoomBucket) {
            currentZoomBucket = nextBucket
            scheduleProgressSync()
        }
    }

    fun toggleBookmark() {
        val next = !_uiState.value.bookmarked
        _uiState.value = _uiState.value.copy(bookmarked = next)
        viewModelScope.launch {
            runCatching {
                repo.saveReadingState(
                    paperId,
                    SaveReadingRequest(
                        page = _uiState.value.currentPage,
                        scroll = _uiState.value.scrollFraction,
                        zoom = currentZoomBucket,
                        bookmarked = next,
                        observed = System.currentTimeMillis() / 1000.0
                    )
                )
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(error = repo.network.formatThrowable(err))
            }
        }
    }

    fun toggleOffline() {
        val current = _uiState.value
        if (current.isDownloadingOffline) return
        viewModelScope.launch {
            if (current.isOffline) {
                repo.removePaperOffline(paperId)
                _uiState.value = _uiState.value.copy(isOffline = false, syncStatusText = "已取消本机离线缓存")
            } else {
                _uiState.value = _uiState.value.copy(isDownloadingOffline = true)
                runCatching {
                    repo.cachePaperOffline(paperId, fileUrl)
                }.onSuccess { cached ->
                    _uiState.value = _uiState.value.copy(
                        isOffline = true,
                        isDownloadingOffline = false,
                        localPdfPath = cached.absolutePath,
                        syncStatusText = "已离线缓存，无网可读"
                    )
                }.onFailure { err ->
                    _uiState.value = _uiState.value.copy(
                        isDownloadingOffline = false,
                        error = repo.network.formatThrowable(err)
                    )
                }
            }
        }
    }

    fun toggleBoxMarkMode() {
        val next = !_uiState.value.isBoxMarkMode
        _uiState.value = _uiState.value.copy(
            isBoxMarkMode = next,
            selectionPage = null,
            selectionAnchorIdx = null,
            selectionEndIdx = null,
            pendingBoxRect = null
        )
    }

    fun startLongPressSelection(page: Int, nx: Float, ny: Float) {
        val st = _uiState.value
        val cachedWords = st.pageWordsByPage[page]
        if (cachedWords != null) {
            applyLongPressHit(page, cachedWords, nx, ny)
            return
        }
        val path = st.localPdfPath ?: return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isExtractingText = true)
            val words = PdfBoxTextExtractor.extractPageWords(File(path), page)
            putCachedPageWords(page, words)
            _uiState.value = _uiState.value.copy(isExtractingText = false)
            applyLongPressHit(page, words, nx, ny)
        }
    }

    private fun applyLongPressHit(page: Int, words: List<PdfWordBox>, nx: Float, ny: Float) {
        val hitIdx = PdfBoxTextExtractor.findWordIndexAt(words, nx, ny)
        if (hitIdx >= 0) {
            _uiState.value = _uiState.value.copy(
                selectionPage = page,
                selectionAnchorIdx = hitIdx,
                selectionEndIdx = hitIdx,
                selectedAnnotation = null,
                isBoxMarkMode = false,
                pendingBoxRect = null
            )
        } else {
            showToast("该位置未识别到可选文字，可在批注列表使用「框选」")
        }
    }

    fun updateSelectionRange(page: Int, anchorIdx: Int, endIdx: Int) {
        val st = _uiState.value
        if (st.selectionPage != page) return
        val words = st.pageWordsByPage[page] ?: return
        if (words.isEmpty()) return
        val clampedAnchor = anchorIdx.coerceIn(0, words.lastIndex)
        val clampedEnd = endIdx.coerceIn(0, words.lastIndex)
        if (st.selectionAnchorIdx == clampedAnchor && st.selectionEndIdx == clampedEnd) return
        _uiState.value = st.copy(
            selectionAnchorIdx = clampedAnchor,
            selectionEndIdx = clampedEnd
        )
    }

    fun clearSelection() {
        _uiState.value = _uiState.value.copy(
            selectionPage = null,
            selectionAnchorIdx = null,
            selectionEndIdx = null,
            isBoxMarkMode = false,
            pendingBoxRect = null
        )
    }

    fun setPendingBoxRect(rect: List<Float>) {
        _uiState.value = _uiState.value.copy(pendingBoxRect = rect)
    }

    fun buildSelectedQuoteAndRects(): Pair<String, List<List<Float>>> {
        val st = _uiState.value
        val page = st.selectionPage ?: return "" to emptyList()
        val words = st.pageWordsByPage[page].orEmpty()
        val a = st.selectionAnchorIdx ?: return "" to emptyList()
        val b = st.selectionEndIdx ?: a
        return PdfBoxTextExtractor.buildSelectionPayload(words, a, b)
    }

    fun selectAnnotation(ann: PaperAnnotationDto?) {
        _uiState.value = _uiState.value.copy(selectedAnnotation = ann)
    }

    fun quickSaveHighlight() {
        val selPage = _uiState.value.selectionPage ?: return
        val (quote, rects) = buildSelectedQuoteAndRects()
        quickSaveHighlightDirect(selPage, quote, rects)
    }

    fun quickSaveHighlightDirect(page: Int, quote: String, rects: List<List<Float>>) {
        val cleanQuote = quote.trim()
        if (cleanQuote.isEmpty() || rects.isEmpty()) return
        val req = SaveAnnotationRequest(
            page = page,
            text = "高亮",
            color = appSettings.value.defaultHighlightColor,
            quote = cleanQuote,
            rects = rects.take(120)
        )
        viewModelScope.launch {
            runCatching {
                repo.addPaperAnnotation(paperId, req)
            }.onSuccess { created ->
                _uiState.value = _uiState.value.copy(
                    annotations = _uiState.value.annotations + created,
                    selectionPage = null,
                    selectionAnchorIdx = null,
                    selectionEndIdx = null,
                    isBoxMarkMode = false,
                    pendingBoxRect = null,
                    syncStatusText = "已高亮并同步"
                )
                showToast("已高亮并同步")
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(error = repo.network.formatThrowable(err))
            }
        }
    }

    fun saveNewAnnotation(
        mode: AnnotationComposerMode,
        color: String,
        noteText: String,
        quote: String,
        rects: List<List<Float>>,
        boxRect: List<Float>?,
        targetPage: Int = _uiState.value.currentPage,
        onDone: () -> Unit
    ) {
        val effectiveText = when (mode) {
            AnnotationComposerMode.HIGHLIGHT -> noteText.trim().ifEmpty { "高亮" }
            else -> noteText.trim()
        }
        val req = when (mode) {
            AnnotationComposerMode.HIGHLIGHT -> SaveAnnotationRequest(
                page = targetPage,
                text = effectiveText,
                color = color,
                quote = quote,
                rects = rects
            )
            AnnotationComposerMode.RECT_BOX -> SaveAnnotationRequest(
                page = targetPage,
                text = effectiveText,
                rect = boxRect,
                color = color
            )
            AnnotationComposerMode.PAGE_NOTE -> SaveAnnotationRequest(
                page = targetPage,
                text = effectiveText,
                color = color
            )
        }

        viewModelScope.launch {
            runCatching {
                repo.addPaperAnnotation(paperId, req)
            }.onSuccess { created ->
                _uiState.value = _uiState.value.copy(
                    annotations = _uiState.value.annotations + created,
                    selectedAnnotation = created,
                    selectionPage = null,
                    isBoxMarkMode = false,
                    selectionAnchorIdx = null,
                    selectionEndIdx = null,
                    pendingBoxRect = null,
                    syncStatusText = "批注已同步到知序账号"
                )
                showToast("批注已同步到知序")
                onDone()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(error = repo.network.formatThrowable(err))
            }
        }
    }

    fun updateAnnotation(
        annotationId: String,
        page: Int,
        color: String,
        noteText: String,
        quote: String,
        rects: List<List<Float>>,
        boxRect: List<Float>?,
        onDone: () -> Unit
    ) {
        val effectiveText = noteText.trim().ifEmpty { if (rects.isNotEmpty()) "高亮" else "" }
        val req = SaveAnnotationRequest(
            page = page,
            text = effectiveText,
            rect = boxRect,
            color = color,
            quote = quote,
            rects = rects
        )
        viewModelScope.launch {
            runCatching {
                repo.updatePaperAnnotation(paperId, annotationId, req)
            }.onSuccess { updated ->
                _uiState.value = _uiState.value.copy(
                    annotations = _uiState.value.annotations.map { if (it.id == annotationId) updated else it },
                    selectedAnnotation = if (_uiState.value.selectedAnnotation?.id == annotationId) updated else _uiState.value.selectedAnnotation,
                    syncStatusText = "批注已更新并同步"
                )
                showToast("批注已更新并同步")
                onDone()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(error = repo.network.formatThrowable(err))
            }
        }
    }

    fun deleteAnnotation(annotationId: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            runCatching {
                repo.deletePaperAnnotation(paperId, annotationId)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    annotations = _uiState.value.annotations.filterNot { it.id == annotationId },
                    selectedAnnotation = if (_uiState.value.selectedAnnotation?.id == annotationId) null else _uiState.value.selectedAnnotation,
                    syncStatusText = "已删除批注"
                )
                showToast("已删除批注")
                onDone()
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(error = repo.network.formatThrowable(err))
            }
        }
    }

    fun showToast(message: String) {
        toastJob?.cancel()
        _uiState.value = _uiState.value.copy(toastMessage = message)
        toastJob = viewModelScope.launch {
            delay(2200L)
            if (_uiState.value.toastMessage == message) {
                _uiState.value = _uiState.value.copy(toastMessage = null)
            }
        }
    }

    fun dismissError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun setPdfColorFilterMode(mode: PdfColorFilterMode) {
        viewModelScope.launch { repo.prefs.setPdfColorFilterMode(mode) }
    }

    fun setKeepScreenOn(enabled: Boolean) {
        viewModelScope.launch { repo.prefs.setKeepScreenOn(enabled) }
    }

    private fun scheduleProgressSync() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(450L)
            runCatching {
                repo.saveReadingState(
                    paperId,
                    SaveReadingRequest(
                        page = _uiState.value.currentPage,
                        scroll = _uiState.value.scrollFraction,
                        zoom = currentZoomBucket,
                        observed = System.currentTimeMillis() / 1000.0
                    )
                )
            }.onSuccess {
                _uiState.value = _uiState.value.copy(syncStatusText = "已同步第 ${_uiState.value.currentPage} 页")
            }
        }
    }

    class Factory(
        private val paperId: String,
        private val initialTitle: String,
        private val initialPages: Int,
        private val fileUrl: String,
        private val repo: ZhixuRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            PaperReaderViewModel(paperId, initialTitle, initialPages, fileUrl, repo) as T
    }
}
