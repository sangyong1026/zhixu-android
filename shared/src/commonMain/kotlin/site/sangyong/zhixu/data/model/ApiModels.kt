package site.sangyong.zhixu.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class ApiErrorResponse(
    val detail: JsonElement? = null,
    val code: String? = null
)

@Serializable
data class WorkspaceDto(
    val id: String = "",
    val name: String = ""
)

@Serializable
data class SessionResponse(
    val authenticated: Boolean = false,
    val initialized: Boolean = false,
    val username: String? = null,
    val role: String? = null,
    val workspace: WorkspaceDto? = null,
    val permissions: List<String> = emptyList(),
    @SerialName("ai_enabled") val aiEnabled: Boolean = false,
    @SerialName("shared_space_enabled") val sharedSpaceEnabled: Boolean = false,
    val csrf: String = "",
    @SerialName("editor_enabled") val editorEnabled: Boolean = false,
    @SerialName("studio_enabled") val studioEnabled: Boolean = false,
    @SerialName("agent_enabled") val agentEnabled: Boolean = false,
    @SerialName("can_setup") val canSetup: Boolean = false
)

@Serializable
data class LoginRequest(
    val username: String,
    val password: String
)

@Serializable
data class LoginResponse(
    val ok: Boolean = false,
    val csrf: String = ""
)

@Serializable
data class OkResponse(
    val ok: Boolean = false
)

@Serializable
data class PushDeviceRegisterRequest(
    val token: String,
    @SerialName("device_id") val deviceId: String,
    val platform: String = "android",
    @SerialName("notify_agent") val notifyAgent: Boolean = true,
    @SerialName("notify_speaker") val notifySpeaker: Boolean = true
)

@Serializable
data class ActiveSessionsResponse(
    val sessions: List<ActiveSpeakerSession> = emptyList()
)

@Serializable
data class ActiveSpeakerSession(
    val id: String,
    val title: String,
    val page: Int = 0,
    val total: Int = 0,
    val live: Boolean = false,
    @SerialName("sources_revision") val sourcesRevision: Int = 0,
    val kind: String = "published",
    val target: String = "",
    @SerialName("has_notes") val hasNotes: Boolean? = null
)

@Serializable
data class SpeakerSlide(
    val id: String,
    val title: String = "",
    val notes: String = ""
)

@Serializable
data class SpeakerSource(
    val id: String,
    val name: String,
    val format: String,
    val pages: Int? = null,
    val map: Map<String, JsonElement> = emptyMap(),
    val url: String
) {
    fun mappedPdfPageForSlide(slideId: String): Int? {
        if (!isPdf) return null
        val el = map[slideId] ?: return null
        return el.jsonPrimitive.intOrNull
    }

    fun mappedAnchorForSlide(slideId: String): String? {
        if (!isHtmlDocument) return null
        val el = map[slideId] ?: return null
        return el.jsonPrimitive.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
    }

    val hasAnyMapping: Boolean
        get() = map.isNotEmpty()

    val isPdf: Boolean
        get() = format.equals("pdf", ignoreCase = true)

    val isHtmlDocument: Boolean
        get() = format.lowercase() in setOf("html", "htm", "docx", "markdown", "text")

    val isSupportedFormat: Boolean
        get() = isPdf || isHtmlDocument
}

@Serializable
data class SpeakerNotesResponse(
    val id: String,
    val title: String,
    val page: Int = 0,
    val total: Int = 0,
    val live: Boolean = false,
    @SerialName("sources_revision") val sourcesRevision: Int = 0,
    val key: String,
    val slides: List<SpeakerSlide> = emptyList(),
    val sources: List<SpeakerSource> = emptyList(),
    @SerialName("default_source") val defaultSource: String = ""
)

@Serializable
data class SpeakerStatusResponse(
    val id: String,
    val title: String = "",
    val page: Int = 0,
    val total: Int = 0,
    val live: Boolean = false,
    @SerialName("sources_revision") val sourcesRevision: Int = 0
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String
)

@Serializable
data class PaperSourceBacklinkDto(
    val id: String,
    val title: String = "",
    val date: String = "",
    val url: String = ""
)

@Serializable
data class ReadingStateDto(
    val page: Int = 1,
    val furthest: Int = 0,
    val scroll: Double = 0.0,
    val zoom: String = "fit",
    val bookmarked: Boolean = false,
    @SerialName("last_read") val lastRead: Double? = null,
    val observed: Double = 0.0,
    @SerialName("server_time") val serverTime: Double? = null
)

@Serializable
data class PaperDto(
    val id: String,
    val title: String,
    val pages: Int = 1,
    val created: Double = 0.0,
    val manual: Boolean = false,
    @SerialName("category_id") val categoryId: String? = null,
    val sources: List<PaperSourceBacklinkDto> = emptyList(),
    @SerialName("file_url") val fileUrl: String = "",
    @SerialName("download_url") val downloadUrl: String = "",
    @SerialName("reader_url") val readerUrl: String = "",
    @SerialName("thumbnail_url") val thumbnailUrl: String = "",
    @SerialName("thumbnail_state") val thumbnailState: String = "pending",
    val bookmarked: Boolean = false,
    val reading: ReadingStateDto? = null,
    @SerialName("note_count") val noteCount: Int = 0
)

@Serializable
data class LiteratureResponse(
    val categories: List<CategoryDto> = emptyList(),
    val papers: List<PaperDto> = emptyList()
)

@Serializable
data class ReadingOverviewResponse(
    val papers: List<PaperDto> = emptyList(),
    val categories: List<CategoryDto> = emptyList(),
    val notes: List<ReadingIndexNoteDto> = emptyList()
)

@Serializable
data class ReadingIndexNoteDto(
    val id: String,
    val document: String,
    val page: Int,
    val text: String = "",
    val color: String = "yellow",
    val quote: String = "",
    val created: Double = 0.0,
    val updated: Double = 0.0
)

@Serializable
data class SaveReadingRequest(
    val page: Int,
    val scroll: Double? = null,
    val zoom: String? = null,
    val bookmarked: Boolean? = null,
    val observed: Double
)

@Serializable
data class UploadPaperResponse(
    val id: String,
    val title: String,
    val duplicate: Boolean = false,
    val pages: Int = 1
)

@Serializable
data class ClassifyRequest(
    val ids: List<String>,
    @SerialName("category_id") val categoryId: String? = null,
    val title: String? = null
)

@Serializable
data class CreateCategoryRequest(
    val name: String
)

@Serializable
data class DeleteCategoryResponse(
    val ok: Boolean = false,
    @SerialName("papers_moved") val papersMoved: Int = 0,
    val destination: String = "未分类"
)

@Serializable
data class ReorderCategoriesRequest(
    val ids: List<String>,
    val previous: List<String>
)

@Serializable
data class StartSpeakerRequest(
    val kind: String,
    val target: String
)

@Serializable
data class StartSpeakerResponse(
    val id: String,
    val title: String = "",
    val total: Int = 0,
    val legacy: Boolean = false
)

@Serializable
data class WithdrawMaterialRequest(
    val version: String
)

@Serializable
data class WithdrawMaterialResponse(
    val ok: Boolean = false,
    @SerialName("draft_id") val draftId: String = ""
)

@Serializable
data class MaterialVisibilityRequest(
    val published: Boolean,
    val version: String
)

@Serializable
data class PaperAnnotationDto(
    val id: String,
    val page: Int,
    val text: String = "",
    val rect: List<Float>? = null,
    val color: String = "yellow",
    val quote: String = "",
    val rects: List<List<Float>> = emptyList(),
    val created: Double = 0.0,
    val updated: Double = 0.0
)

@Serializable
data class SaveAnnotationRequest(
    val page: Int,
    val text: String = "",
    val rect: List<Float>? = null,
    val color: String = "yellow",
    val quote: String = "",
    val rects: List<List<Float>> = emptyList()
)

@Serializable
data class MaterialPaperRefDto(
    val id: String = "",
    val title: String = "",
    val path: String = "",
    val pages: Int = 0
)

@Serializable
data class MaterialAttachmentDto(
    val name: String = "",
    val url: String = "",
    @SerialName("download_url") val downloadUrl: String = ""
)

@Serializable
data class MaterialDto(
    val id: String,
    val title: String,
    val topic: String = "",
    val date: String = "",
    val description: String = "",
    val version: String = "",
    val updated: Double = 0.0,
    val editable: Boolean = false,
    @SerialName("pdf_exportable") val pdfExportable: Boolean = false,
    val url: String = "",
    @SerialName("presentation_url") val presentationUrl: String? = null,
    @SerialName("cover_url") val coverUrl: String = "",
    @SerialName("notes_url") val notesUrl: String = "",
    @SerialName("has_papers") val hasPapers: Boolean = false,
    val papers: List<MaterialPaperRefDto> = emptyList(),
    val attachments: List<MaterialAttachmentDto> = emptyList()
)

@Serializable
data class SpeakerManageSourceItem(
    val id: String,
    val name: String = "",
    val format: String = "",
    val pages: Int? = null
)

@Serializable
data class SpeakerManageSourcesResponse(
    val available: List<String> = emptyList(),
    val slides: List<SpeakerSlide> = emptyList(),
    val sources: List<SpeakerManageSourceItem> = emptyList()
)

@Serializable
data class AttachBundleSourceRequest(
    val path: String
)

@Serializable
data class AttachSourceResponse(
    val id: String = ""
)

@Serializable
data class StudioResponse(
    val items: List<StudioItemDto> = emptyList(),
    val workspace: WorkspaceDto? = null,
    val permissions: List<String> = emptyList(),
    @SerialName("agent_enabled") val agentEnabled: Boolean = false
)

@Serializable
data class StudioItemDto(
    val id: String,
    val kind: String,
    val title: String,
    val status: String = "draft",
    @SerialName("has_draft") val hasDraft: Boolean = false,
    @SerialName("has_unpublished_changes") val hasUnpublishedChanges: Boolean = false,
    val updated: Double = 0.0,
    val editable: Boolean = false,
    @SerialName("pdf_exportable") val pdfExportable: Boolean = false,
    @SerialName("thumbnail_url") val thumbnailUrl: String? = null,
    @SerialName("material_id") val materialId: String = "",
    @SerialName("has_published") val hasPublished: Boolean = false,
    @SerialName("published_url") val publishedUrl: String? = null,
    @SerialName("presentation_url") val presentationUrl: String? = null,
    @SerialName("published_presentation_url") val publishedPresentationUrl: String? = null,
    val topic: String = ""
)

@Serializable
data class CreateDraftResponse(
    val id: String,
    @SerialName("material_id") val materialId: String = "",
    val repeated: Boolean = false
)

@Serializable
data class ImportedPresentationDto(
    val format: String = "",
    val pages: Int = 0
)

@Serializable
data class DraftUploadMetaDto(
    val title: String = "",
    val topic: String = "",
    val date: String = "",
    val entry: String = "",
    val cover: String = ""
)

@Serializable
data class DraftUploadResponse(
    @SerialName("task_id") val taskId: String = "",
    val meta: DraftUploadMetaDto? = null,
    val imported: ImportedPresentationDto? = null,
    @SerialName("presentation_url") val presentationUrl: String? = null
)

@Serializable
data class ExportPdfRequest(
    val revision: String? = null
)

@Serializable
data class PdfExportResponse(
    val id: String,
    val state: String,
    val revision: String = "",
    val version: String = "",
    val message: String = "",
    @SerialName("download_url") val downloadUrl: String? = null
)

@Serializable
data class AndroidReleaseDto(
    val available: Boolean = false,
    val versionCode: Int = 0,
    val versionName: String = "",
    val filename: String = "",
    val downloadUrl: String = "",
    val sha256: String = "",
    val sizeBytes: Long = 0L,
    val notes: String = "",
    val publishedAt: String = ""
)
