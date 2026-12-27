package site.sangyong.zhixu.data.repository

import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.json.JsonObject
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.AgentAnnotationSelection
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentDeleteResponse
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentFilesResponse
import site.sangyong.zhixu.data.model.AgentPaperSelection
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentUiContextPayload
import site.sangyong.zhixu.data.model.AgentUserActionPayload
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.DeckPreviewResponse
import site.sangyong.zhixu.data.model.DeleteCategoryResponse
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.prefs.AppSettings

const val ZHIXU_DEFAULT_BASE_URL: String = "https://zhixu.sangyong.site"
const val ZHIXU_AGENT_MAX_FILE_BYTES: Long = 20L * 1024L * 1024L

/**
 * Platform-neutral cancellable handle for an open SSE stream (OkHttp EventSource on Android, Ktor Job on iOS/Desktop).
 */
fun interface CancellableStream {
    fun cancel()
}

data class ParsedApiError(
    val httpStatus: Int? = null,
    val code: String? = null,
    val message: String
)

data class PreparedUploadFile(
    val localPath: String,
    val displayName: String,
    val mimeType: String?
)

/**
 * Multiplatform domain gateway powering shared Agent, Speaker, Library, Home, Login, and Account controllers.
 * Implemented by Android's ZhixuRepository now, and by iOS/Desktop Ktor repositories in Phase 3+.
 */
interface ZhixuGateway {
    val appSettingsFlow: Flow<AppSettings>
    val builtinFontSpFlow: Flow<Float>

    // Auth & Session
    suspend fun getSavedBaseUrl(): String
    suspend fun getSavedUsername(): String?
    suspend fun getSavedRole(): String?
    suspend fun currentOrigin(): String
    suspend fun currentUsername(): String?
    suspend fun checkSession(): SessionResponse
    suspend fun login(serverUrl: String, username: String, password: String): SessionResponse
    suspend fun logout()

    // Speaker
    suspend fun getActiveSpeakerSessions(): List<ActiveSpeakerSession>
    suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse
    suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse
    suspend fun getSpeakerSource(key: String): String?
    suspend fun setSpeakerSource(key: String, sourceId: String)
    suspend fun getDismissedUnmappedIds(): Set<String>
    suspend fun addDismissedUnmappedId(sourceId: String)
    suspend fun getSpeakerReadingMode(key: String, sourceId: String): Boolean
    suspend fun setSpeakerReadingMode(key: String, sourceId: String, independent: Boolean)
    suspend fun setBuiltinFontSp(sp: Float)
    suspend fun ensureSpeakerPdfCachedPath(source: SpeakerSource, revision: Int): String
    suspend fun ensureSpeakerHtmlCachedPath(source: SpeakerSource, revision: Int): String

    // Home & Library
    suspend fun getCachedReadingOverview(): ReadingOverviewResponse? = null
    suspend fun getReadingOverview(): ReadingOverviewResponse
    suspend fun isPaperOffline(paperId: String): Boolean
    suspend fun cachePaperOfflinePath(paperId: String, fileUrl: String): String
    suspend fun removePaperOffline(paperId: String)
    suspend fun createCategory(name: String): CategoryDto
    suspend fun deleteCategory(categoryId: String): DeleteCategoryResponse
    suspend fun reorderCategories(ids: List<String>, previous: List<String>): OkResponse
    suspend fun classifyPaper(paperId: String, categoryId: String?, title: String? = null): OkResponse
    suspend fun deletePaper(paperId: String): OkResponse

    // Agent
    suspend fun getAgentCapabilities(): AgentCapabilitiesResponse
    suspend fun getAgentConversations(): List<AgentConversationSummary>
    suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse
    suspend fun getAgentTask(taskId: String): AgentTaskDto
    suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse
    suspend fun sendAgentMessage(
        instruction: String,
        operationId: String,
        conversationId: String?,
        papers: List<AgentPaperSelection> = emptyList(),
        annotations: List<AgentAnnotationSelection> = emptyList(),
        fileIds: List<String> = emptyList(),
        draftRevision: String? = null,
        slideId: String? = null,
        userAction: AgentUserActionPayload? = null,
        visualIntent: String? = null,
        researchLayout: String? = null,
        webSearch: Boolean = false,
        uiContext: AgentUiContextPayload? = null
    ): AgentTaskDto
    suspend fun cancelAgentTask(taskId: String): AgentTaskDto
    suspend fun retryAgentTask(taskId: String, operationId: String): AgentTaskDto
    suspend fun getAgentFiles(): AgentFilesResponse
    suspend fun uploadAgentFilePath(localPath: String, displayFileName: String, mimeType: String?): AgentFileDto
    suspend fun deleteAgentFile(fileId: String): AgentDeleteResponse
    suspend fun createDraftPreview(draftId: String): DeckPreviewResponse
    suspend fun applyDraftHistory(draftId: String, direction: String, revision: String, operationId: String): JsonObject
    suspend fun exportDeckToPdfPath(isDraft: Boolean, targetId: String): String
    suspend fun downloadAgentArtifactPath(url: String, fileName: String, keyHint: String = ""): String
    fun openAgentEventStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): CancellableStream

    // Error translation
    fun formatError(t: Throwable): String
    fun parseApiError(t: Throwable): ParsedApiError
    fun httpStatusCode(t: Throwable): Int?
}
