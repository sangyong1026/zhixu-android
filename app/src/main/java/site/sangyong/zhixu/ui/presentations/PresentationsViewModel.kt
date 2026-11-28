package site.sangyong.zhixu.ui.presentations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.repository.DeckHtmlNoteItem
import site.sangyong.zhixu.data.repository.DeckPdfNoteItem
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File

data class PresentationCardItem(
    val id: String,
    val kind: String, // "published" | "draft"
    val title: String,
    val topic: String,
    val date: String,
    val statusLabel: String,
    val coverUrl: String,
    val previewUrl: String = "",
    val pdfExportable: Boolean,
    val notesPdfUrl: String?,
    val attachmentPdfs: List<MaterialAttachmentDto> = emptyList(),
    val paperPaths: Set<String> = emptySet(),
    val paperIds: Set<String> = emptySet(),
    val liveSession: ActiveSpeakerSession? = null,
    val version: String = "",
    val materialId: String = "",
    val editable: Boolean = false
) {
    val supportsInstantWebPreview: Boolean
        get() = kind == "draft" ||
            previewUrl.lowercase().endsWith(".html") ||
            previewUrl.lowercase().endsWith(".htm")
}

data class DeckNotesPreviewState(
    val item: PresentationCardItem,
    val slides: List<SpeakerSlide> = emptyList(),
    val pdfNotes: List<DeckPdfNoteItem> = emptyList(),
    val htmlNotes: List<DeckHtmlNoteItem> = emptyList(),
    val filteredOutPaperCount: Int = 0,
    val openingPdfKey: String? = null,
    val isLoading: Boolean = false,
    val error: String? = null
)

data class PresentationsUiState(
    val isLoading: Boolean = true,
    val isRefreshing: Boolean = false,
    val isMutating: Boolean = false,
    val activeSessions: List<ActiveSpeakerSession> = emptyList(),
    val items: List<PresentationCardItem> = emptyList(),
    val busyItemId: String? = null,
    val busyMessage: String? = null,
    val notesDialog: DeckNotesPreviewState? = null,
    val notice: String? = null,
    val error: String? = null
)

class PresentationsViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(PresentationsUiState())
    val uiState: StateFlow<PresentationsUiState> = _uiState.asStateFlow()

    val builtinFontSp: StateFlow<Float> = repo.prefs.builtinFontSpFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 19f)

    fun adjustBuiltinFont(delta: Float) {
        val next = (builtinFontSp.value + delta).coerceIn(15f, 26f)
        viewModelScope.launch { repo.prefs.setBuiltinFontSp(next) }
    }

    init {
        refresh(initial = true)
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = initial && _uiState.value.items.isEmpty(),
                isRefreshing = !initial,
                error = null
            )
            try {
                val activeDef = async { runCatching { repo.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                val matsDef = async { repo.getMaterials() }
                val studioDef = async { repo.getStudioIfAllowed() }

                val sessions = activeDef.await()
                val mats = matsDef.await()
                val studio = studioDef.await()

                val sessionByTarget = sessions.associateBy { "${it.kind}:${it.target}" }
                val matById = mats.associateBy { it.id }

                val cards = mutableListOf<PresentationCardItem>()
                val seenMatIds = mutableSetOf<String>()

                // Include studio drafts/published first if user is creator/admin
                studio?.items?.forEach { s ->
                    if (s.kind == "published") seenMatIds.add(s.id)
                    if (s.materialId.isNotEmpty()) seenMatIds.add(s.materialId)
                    val matchingMat = matById[s.materialId]
                    val notesPdf = matchingMat?.notesUrl?.takeIf { it.lowercase().endsWith(".pdf") }
                    val matPaperPaths = matchingMat?.papers?.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }?.toSet().orEmpty()
                    val matPaperIds = matchingMat?.papers?.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } }?.toSet().orEmpty()
                    cards.add(
                        PresentationCardItem(
                            id = s.id,
                            kind = s.kind,
                            title = s.title.ifBlank { "未命名演示" },
                            topic = s.topic.ifBlank { "未分类" },
                            date = matchingMat?.date.orEmpty(),
                            statusLabel = if (s.kind == "draft") {
                                if (s.hasPublished) "草稿（有未发布更新）" else "草稿"
                            } else "已发布",
                            coverUrl = s.thumbnailUrl ?: matchingMat?.coverUrl.orEmpty(),
                            previewUrl = if (s.kind == "published") (s.publishedUrl ?: matchingMat?.url.orEmpty()) else "",
                            pdfExportable = s.pdfExportable,
                            notesPdfUrl = notesPdf,
                            attachmentPdfs = ZhixuRepository.filterPdfAttachments(
                                attachments = matchingMat?.attachments.orEmpty(),
                                materialPaperPaths = matPaperPaths,
                                notesUrl = notesPdf
                            ),
                            paperPaths = matPaperPaths,
                            paperIds = matPaperIds,
                            liveSession = sessionByTarget["${s.kind}:${s.id}"],
                            version = matchingMat?.version.orEmpty(),
                            materialId = s.materialId.ifBlank { if (s.kind == "published") s.id else "" },
                            editable = s.editable
                        )
                    )
                }

                // Add remaining published materials
                mats.forEach { m ->
                    if (m.id in seenMatIds) return@forEach
                    val notesPdf = m.notesUrl.takeIf { it.lowercase().endsWith(".pdf") }
                    val matPaperPaths = m.papers.mapNotNull { it.path.takeIf { p -> p.isNotBlank() } }.toSet()
                    val matPaperIds = m.papers.mapNotNull { it.id.takeIf { id -> id.isNotBlank() } }.toSet()
                    cards.add(
                        PresentationCardItem(
                            id = m.id,
                            kind = "published",
                            title = m.title.ifBlank { "未命名演示" },
                            topic = m.topic.ifBlank { "未分类" },
                            date = m.date,
                            statusLabel = "已发布",
                            coverUrl = m.coverUrl,
                            previewUrl = m.url,
                            pdfExportable = m.pdfExportable,
                            notesPdfUrl = notesPdf,
                            attachmentPdfs = ZhixuRepository.filterPdfAttachments(
                                attachments = m.attachments,
                                materialPaperPaths = matPaperPaths,
                                notesUrl = notesPdf
                            ),
                            paperPaths = matPaperPaths,
                            paperIds = matPaperIds,
                            liveSession = sessionByTarget["published:${m.id}"],
                            version = m.version,
                            materialId = m.id,
                            editable = m.editable
                        )
                    )
                }

                // Live sessions first
                val ordered = cards.sortedByDescending { it.liveSession != null }
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    activeSessions = sessions,
                    items = ordered,
                    error = null
                )
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    error = repo.network.formatThrowable(t)
                )
            }
        }
    }

    fun openInstantPreview(
        item: PresentationCardItem,
        onReady: (title: String, url: String, kind: String, targetId: String, pdfExportable: Boolean) -> Unit
    ) {
        if (_uiState.value.busyItemId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                busyItemId = item.id,
                busyMessage = "正在打开实时预览…",
                error = null
            )
            runCatching {
                val origin = repo.currentOrigin()
                val rawUrl = if (item.kind == "draft") {
                    repo.createDraftPreview(item.id).url
                } else {
                    item.previewUrl
                }
                if (rawUrl.isBlank()) throw IllegalStateException("该演示文稿暂不支持实时预览。")
                if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) rawUrl else origin + rawUrl
            }.onSuccess { fullUrl ->
                _uiState.value = _uiState.value.copy(busyItemId = null, busyMessage = null)
                onReady(item.title, fullUrl, item.kind, item.id, item.pdfExportable)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busyItemId = null,
                    busyMessage = null,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    fun exportAndPreviewDeck(
        item: PresentationCardItem,
        onReady: (title: String, localPdf: File) -> Unit
    ) {
        if (_uiState.value.busyItemId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                busyItemId = item.id,
                busyMessage = "正在准备原生 PDF 预览…",
                error = null
            )
            runCatching {
                repo.exportDeckToPdf(
                    isDraft = item.kind == "draft",
                    targetId = item.id,
                    onStatus = { msg -> _uiState.value = _uiState.value.copy(busyMessage = msg) }
                )
            }.onSuccess { file ->
                _uiState.value = _uiState.value.copy(busyItemId = null, busyMessage = null)
                onReady(item.title, file)
            }.onFailure { t ->
                _uiState.value = _uiState.value.copy(
                    busyItemId = null,
                    busyMessage = null,
                    error = repo.network.formatThrowable(t)
                )
            }
        }
    }

    fun openStandalonePdfNotes(
        item: PresentationCardItem,
        onReady: (title: String, localPdf: File) -> Unit
    ) {
        val url = item.notesPdfUrl ?: return
        if (_uiState.value.busyItemId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(busyItemId = item.id, busyMessage = "正在缓存讲稿 PDF…", error = null)
            runCatching {
                repo.downloadStandaloneNotesPdf(url, item.id)
            }.onSuccess { file ->
                _uiState.value = _uiState.value.copy(busyItemId = null, busyMessage = null)
                onReady("${item.title} · 讲稿 PDF", file)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busyItemId = null,
                    busyMessage = null,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    fun clearNotice() {
        _uiState.value = _uiState.value.copy(notice = null)
    }

    fun clearError() {
        _uiState.value = _uiState.value.copy(error = null)
    }

    fun openDeckNotes(
        item: PresentationCardItem,
        onOpenPdf: (title: String, localPdf: File) -> Unit = { _, _ -> },
        onOpenHtml: (title: String, localHtml: File) -> Unit = { _, _ -> }
    ) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                notesDialog = DeckNotesPreviewState(item = item, isLoading = true)
            )
            runCatching {
                repo.loadDeckSpeakerNotes(
                    kind = item.kind,
                    targetId = item.id,
                    materialAttachments = item.attachmentPdfs,
                    materialPaperPaths = item.paperPaths,
                    materialPaperIds = item.paperIds,
                    notesPdfUrl = item.notesPdfUrl
                )
            }.onSuccess { bundle ->
                val hasTextNotes = bundle.slides.any { it.notes.isNotBlank() }
                if (!hasTextNotes && bundle.pdfNotes.size == 1 && bundle.htmlNotes.isEmpty()) {
                    val onlyPdf = bundle.pdfNotes.first()
                    runCatching { repo.ensureDeckPdfNoteFile(onlyPdf) }
                        .onSuccess { file ->
                            _uiState.value = _uiState.value.copy(notesDialog = null)
                            onOpenPdf("${item.title} · ${onlyPdf.name}", file)
                        }
                        .onFailure {
                            _uiState.value = _uiState.value.copy(
                                notesDialog = DeckNotesPreviewState(
                                    item = item,
                                    slides = bundle.slides,
                                    pdfNotes = bundle.pdfNotes,
                                    htmlNotes = bundle.htmlNotes,
                                    filteredOutPaperCount = bundle.filteredOutPaperCount,
                                    isLoading = false
                                )
                            )
                        }
                } else if (!hasTextNotes && bundle.pdfNotes.isEmpty() && bundle.htmlNotes.size == 1) {
                    val onlyHtml = bundle.htmlNotes.first()
                    _uiState.value = _uiState.value.copy(notesDialog = null)
                    onOpenHtml("${item.title} · ${onlyHtml.name}", onlyHtml.localFile)
                } else {
                    _uiState.value = _uiState.value.copy(
                        notesDialog = DeckNotesPreviewState(
                            item = item,
                            slides = bundle.slides,
                            pdfNotes = bundle.pdfNotes,
                            htmlNotes = bundle.htmlNotes,
                            filteredOutPaperCount = bundle.filteredOutPaperCount,
                            isLoading = false
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    notesDialog = DeckNotesPreviewState(
                        item = item,
                        isLoading = false,
                        error = repo.network.formatThrowable(err)
                    )
                )
            }
        }
    }

    fun openPdfNote(
        item: PresentationCardItem,
        pdf: DeckPdfNoteItem,
        onOpenPdf: (title: String, localPdf: File) -> Unit
    ) {
        val current = _uiState.value.notesDialog ?: return
        if (current.openingPdfKey != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(notesDialog = current.copy(openingPdfKey = pdf.key, error = null))
            runCatching {
                repo.ensureDeckPdfNoteFile(pdf)
            }.onSuccess { file ->
                _uiState.value = _uiState.value.copy(notesDialog = null)
                onOpenPdf("${item.title} · ${pdf.name}", file)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    notesDialog = current.copy(
                        openingPdfKey = null,
                        error = repo.network.formatThrowable(err)
                    )
                )
            }
        }
    }

    fun dismissDeckNotes() {
        _uiState.value = _uiState.value.copy(notesDialog = null)
    }

    fun deleteDraft(item: PresentationCardItem) {
        if (item.kind != "draft" || _uiState.value.isMutating) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.deleteDraft(item.id)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    notice = "草稿「${item.title}」已移入回收站（保留 3 天）"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.network.formatThrowable(err)
                )
                refresh(initial = false)
            }
        }
    }

    fun withdrawAndDeletePublished(item: PresentationCardItem) {
        if (_uiState.value.isMutating) return
        val mid = item.materialId.ifBlank { item.id }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.withdrawAndDeletePublishedMaterial(mid, item.version)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    notice = "「${item.title}」已撤回并移入回收站（保留 3 天）"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.network.formatThrowable(err)
                )
                refresh(initial = false)
            }
        }
    }

    fun unpublishPublished(item: PresentationCardItem) {
        if (_uiState.value.isMutating) return
        val mid = item.materialId.ifBlank { item.id }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(isMutating = true, error = null)
            runCatching {
                repo.unpublishMaterial(mid, item.version)
            }.onSuccess {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    notice = "已将「${item.title}」从已发布列表下架"
                )
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    error = repo.network.formatThrowable(err)
                )
                refresh(initial = false)
            }
        }
    }

    companion object {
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
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = PresentationsViewModel(repo) as T
    }
}
