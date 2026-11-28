package site.sangyong.zhixu.ui.importpdf

import android.content.Context
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.UploadPaperResponse
import site.sangyong.zhixu.data.repository.ZhixuRepository
import java.io.File

data class ShareImportUiState(
    val isPreparing: Boolean = true,
    val tempPdfFile: File? = null,
    val originalFileName: String = "",
    val editableTitle: String = "",
    val fileSizeBytes: Long = 0L,
    val pageCount: Int = 1,
    val categories: List<CategoryDto> = emptyList(),
    val selectedCategoryId: String? = null,
    val cacheOffline: Boolean = true,
    val isUploading: Boolean = false,
    val uploadedResult: UploadPaperResponse? = null,
    val error: String? = null
)

class ShareImportViewModel(
    private val repo: ZhixuRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareImportUiState())
    val uiState: StateFlow<ShareImportUiState> = _uiState.asStateFlow()

    fun prepareFromUri(context: Context, uri: Uri) {
        viewModelScope.launch {
            _uiState.value = ShareImportUiState(isPreparing = true)
            runCatching {
                val meta = withContext(Dispatchers.IO) {
                    val cr = context.contentResolver
                    var displayName = "分享论文.pdf"
                    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (idx >= 0) displayName = cursor.getString(idx) ?: displayName
                        }
                    }
                    if (!displayName.lowercase().endsWith(".pdf")) displayName += ".pdf"

                    val tmpDir = File(context.cacheDir, "shared_imports").apply { mkdirs() }
                    val outFile = File(tmpDir, "import_${System.currentTimeMillis()}.pdf")
                    cr.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: throw IllegalStateException("无法读取分享的 PDF 文件。")

                    val pageCnt = ParcelFileDescriptor.open(outFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { it.pageCount }
                    }
                    Triple(outFile, displayName, pageCnt)
                }

                val cats = runCatching { repo.getLiterature().categories }.getOrDefault(emptyList())
                val defaultOffline = runCatching { repo.prefs.getAppSettings().defaultCacheOfflineOnImport }.getOrDefault(true)
                Triple(meta, cats, defaultOffline)
            }.onSuccess { prepared ->
                val (file, name, pages) = prepared.first
                val cats = prepared.second
                val defaultOffline = prepared.third
                val cleanTitle = name.removeSuffix(".pdf").removeSuffix(".PDF").take(200)
                _uiState.value = ShareImportUiState(
                    isPreparing = false,
                    tempPdfFile = file,
                    originalFileName = name,
                    editableTitle = cleanTitle,
                    fileSizeBytes = file.length(),
                    pageCount = pages,
                    categories = cats,
                    cacheOffline = defaultOffline
                )
            }.onFailure { err ->
                _uiState.value = ShareImportUiState(
                    isPreparing = false,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    fun updateTitle(title: String) {
        _uiState.value = _uiState.value.copy(editableTitle = title, error = null)
    }

    fun selectCategory(categoryId: String?) {
        _uiState.value = _uiState.value.copy(selectedCategoryId = categoryId)
    }

    fun toggleCacheOffline() {
        _uiState.value = _uiState.value.copy(cacheOffline = !_uiState.value.cacheOffline)
    }

    fun submitImport(
        openAfterImport: Boolean,
        onSuccess: (paperId: String, title: String, pages: Int, duplicate: Boolean, openNow: Boolean) -> Unit
    ) {
        val current = _uiState.value
        val file = current.tempPdfFile ?: return
        if (current.isUploading) return
        viewModelScope.launch {
            _uiState.value = current.copy(isUploading = true, error = null)
            runCatching {
                repo.uploadSharedPdf(
                    localPdfFile = file,
                    displayFileName = current.originalFileName,
                    customTitle = current.editableTitle,
                    categoryId = current.selectedCategoryId,
                    cacheOffline = current.cacheOffline
                )
            }.onSuccess { res ->
                val finalTitle = if (!res.duplicate && current.editableTitle.isNotBlank()) {
                    current.editableTitle.trim()
                } else res.title
                _uiState.value = _uiState.value.copy(isUploading = false, uploadedResult = res)
                onSuccess(res.id, finalTitle, res.pages, res.duplicate, openAfterImport)
            }.onFailure { err ->
                _uiState.value = _uiState.value.copy(
                    isUploading = false,
                    error = repo.network.formatThrowable(err)
                )
            }
        }
    }

    class Factory(private val repo: ZhixuRepository) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T = ShareImportViewModel(repo) as T
    }
}
