package site.sangyong.zhixu.ui.presentations

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import retrofit2.HttpException
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.network.ZhixuNetworkClient
import site.sangyong.zhixu.data.repository.DeckHtmlNoteItem
import site.sangyong.zhixu.data.repository.DeckPdfNoteItem
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File
import java.io.IOException

data class PresentationCardItem(
    val id: String,
    val kind: String, // "published" | "draft"
    val title: String,
    val topic: String,
    val date: String,
    val statusLabel: String,
    val coverUrl: String,
    val previewUrl: String = "",
    val presentationUrl: String = "",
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
        get() = presentationUrl.isNotBlank() ||
            kind == "draft" ||
            previewUrl.lowercase().endsWith(".html") ||
            previewUrl.lowercase().endsWith(".htm")
}

enum class PresentationImportPhase {
    CREATING_DRAFT,
    UPLOADING,
    CONVERTING,
    SUCCESS,
    ERROR
}

data class PresentationImportState(
    val phase: PresentationImportPhase,
    val fileName: String,
    val fileSizeBytes: Long = 0L,
    val bytesUploaded: Long = 0L,
    val totalBytes: Long = 0L,
    val draftId: String = "",
    val title: String = "",
    val format: String = "",
    val pages: Int = 0,
    val presentationUrl: String = "",
    val errorMessage: String? = null,
    val cachedFilePath: String? = null,
    val mimeType: String? = null
)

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
    val canImportPresentation: Boolean = false,
    val activeSessions: List<ActiveSpeakerSession> = emptyList(),
    val items: List<PresentationCardItem> = emptyList(),
    val busyItemId: String? = null,
    val busyMessage: String? = null,
    val importState: PresentationImportState? = null,
    val attachmentUploadMessage: String? = null,
    val notesDialog: DeckNotesPreviewState? = null,
    val notice: String? = null,
    val error: String? = null
) {
    val isImporting: Boolean
        get() = importState?.phase in setOf(
            PresentationImportPhase.CREATING_DRAFT,
            PresentationImportPhase.UPLOADING,
            PresentationImportPhase.CONVERTING
        )
}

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

    private var lastRefreshSuccessMs: Long = 0L

    init {
        hydrateFromCache()
        refresh(initial = true)
    }

    private fun hydrateFromCache() {
        viewModelScope.launch {
            val cachedMats = repo.getCachedMaterials()
            val cachedStudio = repo.getCachedStudio()
            if (cachedMats.isNullOrEmpty() && cachedStudio == null) return@launch
            if (_uiState.value.items.isNotEmpty()) return@launch
            val ordered = buildPresentationCards(
                sessions = emptyList(),
                mats = cachedMats.orEmpty(),
                studio = cachedStudio
            )
            if (ordered.isNotEmpty()) {
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    canImportPresentation = cachedStudio != null,
                    items = ordered
                )
            }
        }
    }

    fun refreshIfStale(minIntervalMs: Long = 10_000L) {
        val now = System.currentTimeMillis()
        if (lastRefreshSuccessMs > 0L && (now - lastRefreshSuccessMs) < minIntervalMs) {
            return
        }
        refresh(initial = false)
    }

    private fun buildPresentationCards(
        sessions: List<ActiveSpeakerSession>,
        mats: List<site.sangyong.zhixu.data.model.MaterialDto>,
        studio: site.sangyong.zhixu.data.model.StudioResponse?
    ): List<PresentationCardItem> {
        val sessionByTarget = sessions.associateBy { "${it.kind}:${it.target}" }
        val matById = mats.associateBy { it.id }

        val cards = mutableListOf<PresentationCardItem>()
        val seenMatIds = mutableSetOf<String>()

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
                    presentationUrl = s.presentationUrl.orEmpty(),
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
                    presentationUrl = m.presentationUrl.orEmpty(),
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

        return cards.sortedByDescending { it.liveSession != null }
    }

    fun refresh(initial: Boolean = false) {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isLoading = initial && _uiState.value.items.isEmpty(),
                isRefreshing = !initial,
                error = null
            )
            try {
                val (sessions, mats, studio) = coroutineScope {
                    val activeDef = async { runCatching { repo.getActiveSpeakerSessions() }.getOrDefault(emptyList()) }
                    val matsDef = async { repo.getMaterials() }
                    val studioDef = async { repo.getStudioIfAllowed() }
                    Triple(activeDef.await(), matsDef.await(), studioDef.await())
                }
                val ordered = buildPresentationCards(sessions, mats, studio)
                lastRefreshSuccessMs = System.currentTimeMillis()
                _uiState.value = _uiState.value.copy(
                    isLoading = false,
                    isRefreshing = false,
                    canImportPresentation = studio != null,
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
                val origin = repo.currentOrigin().trimEnd('/')
                val rawUrl = when {
                    item.presentationUrl.isNotBlank() -> item.presentationUrl
                    item.kind == "draft" -> repo.createDraftPreview(item.id).url
                    else -> item.previewUrl
                }
                if (rawUrl.isBlank()) throw IllegalStateException("该演示文稿暂不支持实时预览。")
                if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                    rawUrl
                } else {
                    origin + (if (rawUrl.startsWith("/")) rawUrl else "/$rawUrl")
                }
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

    fun importPresentationFromUri(context: Context, uri: Uri) {
        if (_uiState.value.isImporting) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.value.importState?.cachedFilePath?.let { oldPath ->
                runCatching { File(oldPath).delete() }
            }
            val copied = try {
                copyUriToTempFile(
                    context = appContext,
                    uri = uri,
                    subDir = "presentation_imports",
                    inferPresentationExtension = true,
                    maxBytes = ZhixuNetworkClient.PRESENTATION_MAX_UPLOAD_BYTES
                )
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    importState = PresentationImportState(
                        phase = PresentationImportPhase.ERROR,
                        fileName = "所选演示文件",
                        errorMessage = t.message ?: "无法读取所选文件。"
                    )
                )
                return@launch
            }
            val (tempFile, displayName, mimeType) = copied
            val validationErr = ZhixuNetworkClient.validatePresentationImportFile(displayName, tempFile.length())
            if (validationErr != null) {
                runCatching { tempFile.delete() }
                _uiState.value = _uiState.value.copy(
                    importState = PresentationImportState(
                        phase = PresentationImportPhase.ERROR,
                        fileName = displayName,
                        fileSizeBytes = tempFile.length(),
                        errorMessage = validationErr
                    )
                )
                return@launch
            }
            executePresentationImport(
                tempFile = tempFile,
                displayName = displayName,
                mimeType = mimeType,
                reuseDraftId = null
            )
        }
    }

    fun retryPresentationImport() {
        val current = _uiState.value.importState ?: return
        if (_uiState.value.isImporting) return
        val cachedPath = current.cachedFilePath ?: return
        val tempFile = File(cachedPath)
        if (!tempFile.isFile || tempFile.length() <= 0L) {
            _uiState.value = _uiState.value.copy(
                importState = current.copy(
                    errorMessage = "临时文件已失效，请重新选择文件上传。"
                )
            )
            return
        }
        viewModelScope.launch {
            executePresentationImport(
                tempFile = tempFile,
                displayName = current.fileName,
                mimeType = current.mimeType,
                reuseDraftId = current.draftId.takeIf { it.isNotBlank() }
            )
        }
    }

    fun dismissImportState() {
        val current = _uiState.value.importState ?: return
        if (_uiState.value.isImporting) return
        current.cachedFilePath?.let { runCatching { File(it).delete() } }
        _uiState.value = _uiState.value.copy(importState = null)
    }

    private suspend fun executePresentationImport(
        tempFile: File,
        displayName: String,
        mimeType: String?,
        reuseDraftId: String?
    ) {
        val sizeBytes = tempFile.length()
        var workingDraftId = reuseDraftId.orEmpty()
        _uiState.value = _uiState.value.copy(
            error = null,
            notice = null,
            importState = PresentationImportState(
                phase = if (workingDraftId.isBlank()) PresentationImportPhase.CREATING_DRAFT else PresentationImportPhase.UPLOADING,
                fileName = displayName,
                fileSizeBytes = sizeBytes,
                totalBytes = sizeBytes,
                draftId = workingDraftId,
                cachedFilePath = tempFile.absolutePath,
                mimeType = mimeType
            )
        )
        try {
            if (workingDraftId.isBlank()) {
                workingDraftId = repo.createEmptyDraft().id
            }
            _uiState.value = _uiState.value.copy(
                importState = _uiState.value.importState?.copy(
                    phase = PresentationImportPhase.UPLOADING,
                    draftId = workingDraftId,
                    bytesUploaded = 0L,
                    totalBytes = sizeBytes
                )
            )
            val res = repo.uploadDraftFile(
                draftId = workingDraftId,
                file = tempFile,
                displayFileName = displayName,
                mimeType = mimeType,
                presentation = true,
                onUploadProgress = { written, total ->
                    val current = _uiState.value.importState ?: return@uploadDraftFile
                    if (written >= total) {
                        _uiState.value = _uiState.value.copy(
                            importState = current.copy(
                                phase = PresentationImportPhase.CONVERTING,
                                bytesUploaded = total,
                                totalBytes = total
                            )
                        )
                    } else {
                        _uiState.value = _uiState.value.copy(
                            importState = current.copy(
                                phase = PresentationImportPhase.UPLOADING,
                                bytesUploaded = written,
                                totalBytes = total
                            )
                        )
                    }
                }
            )
            runCatching { tempFile.delete() }
            val origin = repo.currentOrigin().trimEnd('/')
            val rawUrl = res.presentationUrl?.takeIf { it.isNotBlank() } ?: "/present/draft/$workingDraftId"
            val fullUrl = if (rawUrl.startsWith("http://") || rawUrl.startsWith("https://")) {
                rawUrl
            } else {
                origin + (if (rawUrl.startsWith("/")) rawUrl else "/$rawUrl")
            }
            val resolvedTitle = res.meta?.title?.takeIf { it.isNotBlank() }
                ?: displayName.substringBeforeLast('.').ifBlank { "导入的演示" }
            val pages = res.imported?.pages ?: 0
            val fmt = res.imported?.format.orEmpty()
            _uiState.value = _uiState.value.copy(
                importState = PresentationImportState(
                    phase = PresentationImportPhase.SUCCESS,
                    fileName = displayName,
                    fileSizeBytes = sizeBytes,
                    bytesUploaded = sizeBytes,
                    totalBytes = sizeBytes,
                    draftId = workingDraftId,
                    title = resolvedTitle,
                    format = fmt,
                    pages = pages,
                    presentationUrl = fullUrl
                )
            )
            refresh(initial = false)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val discardDraftId = t is HttpException && t.code() in setOf(404, 409)
            _uiState.value = _uiState.value.copy(
                importState = PresentationImportState(
                    phase = PresentationImportPhase.ERROR,
                    fileName = displayName,
                    fileSizeBytes = sizeBytes,
                    draftId = if (discardDraftId) "" else workingDraftId,
                    errorMessage = repo.network.formatThrowable(t),
                    cachedFilePath = tempFile.absolutePath,
                    mimeType = mimeType
                )
            )
        }
    }

    fun uploadDraftAttachmentFromUri(context: Context, item: PresentationCardItem, uri: Uri) {
        if (item.kind != "draft" || _uiState.value.isMutating || _uiState.value.isImporting) return
        val appContext = context.applicationContext
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                isMutating = true,
                attachmentUploadMessage = "正在准备附件…",
                error = null
            )
            var tempFile: File? = null
            try {
                val (file, displayName, mimeType) = copyUriToTempFile(
                    context = appContext,
                    uri = uri,
                    subDir = "presentation_attachments",
                    inferPresentationExtension = false,
                    maxBytes = ZhixuNetworkClient.PRESENTATION_MAX_UPLOAD_BYTES
                )
                tempFile = file
                val totalSize = file.length().coerceAtLeast(1L)
                _uiState.value = _uiState.value.copy(
                    attachmentUploadMessage = "正在上传附件「$displayName」…"
                )
                repo.uploadDraftFile(
                    draftId = item.id,
                    file = file,
                    displayFileName = displayName,
                    mimeType = mimeType,
                    presentation = false,
                    onUploadProgress = { written, total ->
                        val pct = ((written * 100L) / total.coerceAtLeast(1L)).coerceIn(0L, 100L)
                        _uiState.value = _uiState.value.copy(
                            attachmentUploadMessage = if (written >= total) {
                                "正在保存附件「$displayName」…"
                            } else {
                                "正在上传附件「$displayName」… $pct%"
                            }
                        )
                    }
                )
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    attachmentUploadMessage = null,
                    notice = "已将「$displayName」添加到「${item.title}」的草稿附件（原件保存，未转为演示）"
                )
                refresh(initial = false)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                _uiState.value = _uiState.value.copy(
                    isMutating = false,
                    attachmentUploadMessage = null,
                    error = repo.network.formatThrowable(t)
                )
            } finally {
                runCatching { tempFile?.delete() }
            }
        }
    }

    fun startSpeakerForTarget(
        kind: String,
        targetId: String,
        onOpened: (sid: String) -> Unit
    ) {
        if (_uiState.value.busyItemId != null) return
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                busyItemId = targetId,
                busyMessage = "正在开启手机讲稿…",
                error = null
            )
            runCatching {
                repo.startSpeakerSession(kind, targetId)
            }.onSuccess { started ->
                _uiState.value = _uiState.value.copy(busyItemId = null, busyMessage = null)
                onOpened(started.id)
                refresh(initial = false)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    busyItemId = null,
                    busyMessage = null,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    private suspend fun copyUriToTempFile(
        context: Context,
        uri: Uri,
        subDir: String,
        inferPresentationExtension: Boolean,
        maxBytes: Long
    ): Triple<File, String, String?> = withContext(Dispatchers.IO) {
        val cr = context.contentResolver
        var rawName: String? = null
        var rawSize: Long? = null
        cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameIdx >= 0) rawName = cursor.getString(nameIdx)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) rawSize = cursor.getLong(sizeIdx)
            }
        }
        if (rawSize != null && rawSize!! > maxBytes) {
            throw IllegalArgumentException("文件大小超过 200 MB 上限，请压缩或拆分后再上传。")
        }
        val mimeType = cr.getType(uri)
        var displayName = rawName?.replace("/", "_")?.replace("\\", "_")?.trim().orEmpty()
        if (displayName.isEmpty()) {
            displayName = uri.lastPathSegment?.substringAfterLast('/')?.trim().orEmpty()
        }
        if (inferPresentationExtension && !displayName.contains('.')) {
            val inferredExt = when (mimeType?.lowercase()) {
                "application/pdf" -> ".pdf"
                "application/vnd.ms-powerpoint" -> ".ppt"
                "application/vnd.openxmlformats-officedocument.presentationml.presentation" -> ".pptx"
                else -> ""
            }
            displayName = (displayName.ifBlank { "presentation" }) + inferredExt
        } else if (displayName.isEmpty()) {
            displayName = "upload_${System.currentTimeMillis()}"
        }

        val dir = File(context.cacheDir, subDir).apply { mkdirs() }
        val safeFileName = "${System.currentTimeMillis()}_${displayName.take(80)}"
        val outFile = File(dir, safeFileName)
        try {
            val stream = cr.openInputStream(uri) ?: throw IOException("无法打开所选文件。")
            var copied = 0L
            val buf = ByteArray(64 * 1024)
            stream.use { input ->
                outFile.outputStream().use { output ->
                    while (true) {
                        val read = input.read(buf)
                        if (read <= 0) break
                        copied += read
                        if (copied > maxBytes) {
                            throw IllegalArgumentException("文件大小超过 200 MB 上限，请压缩或拆分后再上传。")
                        }
                        output.write(buf, 0, read)
                    }
                }
            }
            Triple(outFile, displayName, mimeType)
        } catch (t: Throwable) {
            runCatching { outFile.delete() }
            throw t
        }
    }

    override fun onCleared() {
        _uiState.value.importState?.cachedFilePath?.let { path ->
            runCatching { File(path).delete() }
        }
        super.onCleared()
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
