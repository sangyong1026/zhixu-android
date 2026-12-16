package site.sangyong.zhixu.data.network

import kotlinx.serialization.json.JsonObject
import okhttp3.MultipartBody
import okhttp3.ResponseBody
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.Multipart
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Part
import retrofit2.http.Path
import retrofit2.http.Query
import retrofit2.http.Streaming
import retrofit2.http.Url
import site.sangyong.zhixu.data.model.ActiveSessionsResponse
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationsResponse
import site.sangyong.zhixu.data.model.AgentDeleteResponse
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentFilesResponse
import site.sangyong.zhixu.data.model.AgentRetryRequest
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import site.sangyong.zhixu.data.model.AttachBundleSourceRequest
import site.sangyong.zhixu.data.model.AttachSourceResponse
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.ClassifyRequest
import site.sangyong.zhixu.data.model.CreateCategoryRequest
import site.sangyong.zhixu.data.model.CreateDraftResponse
import site.sangyong.zhixu.data.model.DeckHistoryRequest
import site.sangyong.zhixu.data.model.DeckPreviewResponse
import site.sangyong.zhixu.data.model.DeleteCategoryResponse
import site.sangyong.zhixu.data.model.DraftUploadResponse
import site.sangyong.zhixu.data.model.ExportPdfRequest
import site.sangyong.zhixu.data.model.LiteratureResponse
import site.sangyong.zhixu.data.model.LoginRequest
import site.sangyong.zhixu.data.model.LoginResponse
import site.sangyong.zhixu.data.model.MaterialDto
import site.sangyong.zhixu.data.model.MaterialVisibilityRequest
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.PdfExportResponse
import site.sangyong.zhixu.data.model.PushDeviceRegisterRequest
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.ReadingStateDto
import site.sangyong.zhixu.data.model.ReorderCategoriesRequest
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerManageSourcesResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.model.StartSpeakerRequest
import site.sangyong.zhixu.data.model.StartSpeakerResponse
import site.sangyong.zhixu.data.model.StudioResponse
import site.sangyong.zhixu.data.model.UploadPaperResponse
import site.sangyong.zhixu.data.model.WithdrawMaterialRequest
import site.sangyong.zhixu.data.model.WithdrawMaterialResponse

interface ZhixuApi {
    @GET("/api/session")
    suspend fun getSession(): SessionResponse

    @POST("/api/login")
    suspend fun login(@Body request: LoginRequest): LoginResponse

    @POST("/api/logout")
    suspend fun logout(): OkResponse

    // Push notifications (FCM device registration)
    @POST("/api/push/devices")
    suspend fun registerPushDevice(@Body request: PushDeviceRegisterRequest): OkResponse

    @DELETE("/api/push/devices/{deviceId}")
    suspend fun unregisterPushDevice(@Path("deviceId") deviceId: String): OkResponse

    // Speaker companion endpoints
    @GET("/api/speaker/active")
    suspend fun getActiveSpeakerSessions(): ActiveSessionsResponse

    @GET("/api/speaker/{sid}/notes")
    suspend fun getSpeakerNotes(@Path("sid") sid: String): SpeakerNotesResponse

    @GET("/api/speaker/{sid}")
    suspend fun getSpeakerStatus(@Path("sid") sid: String): SpeakerStatusResponse

    @POST("/api/speaker")
    suspend fun startSpeakerSession(@Body request: StartSpeakerRequest): StartSpeakerResponse

    @POST("/api/speaker/{sid}/end")
    suspend fun endSpeakerSession(@Path("sid") sid: String): OkResponse

    @GET("/api/speaker/{sid}/sources")
    suspend fun getSpeakerManageSources(@Path("sid") sid: String): SpeakerManageSourcesResponse

    @POST("/api/speaker/{sid}/sources")
    suspend fun attachBundleSpeakerSource(
        @Path("sid") sid: String,
        @Body request: AttachBundleSourceRequest
    ): AttachSourceResponse

    @DELETE("/api/speaker/{sid}/sources/{sourceId}")
    suspend fun deleteSpeakerSource(
        @Path("sid") sid: String,
        @Path("sourceId") sourceId: String
    ): OkResponse

    // Literature & library endpoints
    @GET("/api/literature")
    suspend fun getLiterature(): LiteratureResponse

    @Multipart
    @POST("/api/literature/upload")
    suspend fun uploadLiteraturePdf(
        @Part file: MultipartBody.Part,
        @Query("category_id") categoryId: String? = null
    ): UploadPaperResponse

    @POST("/api/literature/classify")
    suspend fun classifyLiterature(@Body request: ClassifyRequest): OkResponse

    @POST("/api/literature/classify")
    suspend fun classifyLiteratureRaw(@Body body: JsonObject): OkResponse

    @POST("/api/literature/categories")
    suspend fun createCategory(@Body request: CreateCategoryRequest): CategoryDto

    @DELETE("/api/literature/categories/{cid}")
    suspend fun deleteCategory(@Path("cid") categoryId: String): DeleteCategoryResponse

    @PUT("/api/literature/categories/order")
    suspend fun reorderCategories(@Body request: ReorderCategoriesRequest): OkResponse

    @DELETE("/api/literature/papers/{pid}")
    suspend fun deletePaper(@Path("pid") paperId: String): OkResponse

    // Reading progress & annotations
    @GET("/api/reading")
    suspend fun getReadingOverview(): ReadingOverviewResponse

    @GET("/api/reading/{pid}")
    suspend fun getReadingState(@Path("pid") pid: String): ReadingStateDto

    @PUT("/api/reading/{pid}")
    suspend fun saveReadingState(
        @Path("pid") pid: String,
        @Body request: SaveReadingRequest
    ): ReadingStateDto

    @GET("/api/materials/{mid}/papers/{pid}/annotations")
    suspend fun getPaperAnnotations(
        @Path("mid") mid: String = "library",
        @Path("pid") pid: String
    ): List<PaperAnnotationDto>

    @POST("/api/materials/{mid}/papers/{pid}/annotations")
    suspend fun addPaperAnnotation(
        @Path("mid") mid: String = "library",
        @Path("pid") pid: String,
        @Body request: SaveAnnotationRequest
    ): PaperAnnotationDto

    @PUT("/api/materials/{mid}/papers/{pid}/annotations/{aid}")
    suspend fun updatePaperAnnotation(
        @Path("mid") mid: String = "library",
        @Path("pid") pid: String,
        @Path("aid") aid: String,
        @Body request: SaveAnnotationRequest
    ): PaperAnnotationDto

    @DELETE("/api/materials/{mid}/papers/{pid}/annotations/{aid}")
    suspend fun deletePaperAnnotation(
        @Path("mid") mid: String = "library",
        @Path("pid") pid: String,
        @Path("aid") aid: String
    ): OkResponse

    // Materials, studio & native PDF deck exports
    @GET("/api/materials")
    suspend fun getMaterials(): List<MaterialDto>

    @GET("/api/studio")
    suspend fun getStudio(): StudioResponse

    @POST("/api/materials/{mid}/export-pdf")
    suspend fun startPublishedPdfExport(
        @Path("mid") mid: String,
        @Body body: ExportPdfRequest = ExportPdfRequest()
    ): PdfExportResponse

    @POST("/api/editor/decks/{did}/export-pdf")
    suspend fun startDraftPdfExport(
        @Path("did") did: String,
        @Body body: ExportPdfRequest = ExportPdfRequest()
    ): PdfExportResponse

    @GET("/api/presentation-exports/{jid}")
    suspend fun getExportStatus(@Path("jid") jid: String): PdfExportResponse

    @GET("/api/app/android/latest")
    suspend fun getLatestAndroidRelease(): AndroidReleaseDto

    // AI Assistant / Agent endpoints
    @GET("/api/agent/capabilities")
    suspend fun getAgentCapabilities(): AgentCapabilitiesResponse

    @GET("/api/agent/conversations")
    suspend fun getAgentConversations(): AgentConversationsResponse

    @DELETE("/api/agent/conversations/{cid}")
    suspend fun deleteAgentConversation(@Path("cid") conversationId: String): AgentDeleteResponse

    @GET("/api/agent/tasks/{tid}")
    suspend fun getAgentTask(@Path("tid") taskId: String): AgentTaskDto

    @GET("/api/agent/tasks/{tid}/conversation")
    suspend fun getAgentConversation(@Path("tid") taskId: String): AgentConversationDetailResponse

    @POST("/api/agent/messages")
    suspend fun sendAgentMessage(@Body body: JsonObject): AgentTaskDto

    @POST("/api/agent/tasks/{tid}/cancel")
    suspend fun cancelAgentTask(@Path("tid") taskId: String): AgentTaskDto

    @POST("/api/agent/tasks/{tid}/retry")
    suspend fun retryAgentTask(
        @Path("tid") taskId: String,
        @Body body: AgentRetryRequest
    ): AgentTaskDto

    @GET("/api/agent/files")
    suspend fun getAgentFiles(): AgentFilesResponse

    @Multipart
    @POST("/api/agent/files")
    suspend fun uploadAgentFile(@Part file: MultipartBody.Part): AgentFileDto

    @DELETE("/api/agent/files/{fid}")
    suspend fun deleteAgentFile(@Path("fid") fileId: String): AgentDeleteResponse

    @POST("/api/editor/decks/{did}/preview")
    suspend fun createDraftPreview(@Path("did") draftId: String): DeckPreviewResponse

    @POST("/api/editor/decks/{did}/history/{direction}")
    suspend fun applyDraftHistory(
        @Path("did") draftId: String,
        @Path("direction") direction: String,
        @Body body: DeckHistoryRequest
    ): JsonObject

    @POST("/api/drafts")
    suspend fun createDraft(@Body body: JsonObject = JsonObject(emptyMap())): CreateDraftResponse

    @Multipart
    @POST("/api/drafts/{did}/upload")
    suspend fun uploadDraftFile(
        @Path("did") draftId: String,
        @Part file: MultipartBody.Part,
        @Query("presentation") presentation: Boolean
    ): DraftUploadResponse

    @DELETE("/api/drafts/{did}")
    suspend fun deleteDraft(@Path("did") draftId: String): OkResponse

    @POST("/api/materials/{mid}/withdraw")
    suspend fun withdrawMaterialToDraft(
        @Path("mid") materialId: String,
        @Body request: WithdrawMaterialRequest
    ): WithdrawMaterialResponse

    @PUT("/api/materials/{mid}/visibility")
    suspend fun setMaterialVisibility(
        @Path("mid") materialId: String,
        @Body request: MaterialVisibilityRequest
    ): OkResponse

    @Streaming
    @GET
    suspend fun streamUrl(@Url relativeOrFullUrl: String): Response<ResponseBody>
}
