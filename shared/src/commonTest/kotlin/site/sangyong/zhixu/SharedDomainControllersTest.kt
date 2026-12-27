package site.sangyong.zhixu

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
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
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.data.repository.ParsedApiError
import site.sangyong.zhixu.data.repository.ZhixuGateway
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import site.sangyong.zhixu.ui.library.LibraryController
import site.sangyong.zhixu.ui.library.LibrarySortMode
import site.sangyong.zhixu.ui.login.LoginController

private open class FakeZhixuGateway : ZhixuGateway {
    override val appSettingsFlow: Flow<AppSettings> = MutableStateFlow(AppSettings())
    override val builtinFontSpFlow: Flow<Float> = MutableStateFlow(19f)

    var sseEmitter: ((AgentSseEvent) -> Unit)? = null
    var loggedInUser: String? = "sean"

    override suspend fun getSavedBaseUrl(): String = "https://zhixu.sangyong.site"
    override suspend fun getSavedUsername(): String? = loggedInUser
    override suspend fun getSavedRole(): String? = "admin"
    override suspend fun currentOrigin(): String = "https://zhixu.sangyong.site"
    override suspend fun currentUsername(): String? = loggedInUser
    override suspend fun checkSession(): SessionResponse =
        SessionResponse(authenticated = true, username = "sean", role = "admin", aiEnabled = true)

    override suspend fun login(serverUrl: String, username: String, password: String): SessionResponse {
        loggedInUser = username
        return SessionResponse(authenticated = true, username = username, role = "admin", aiEnabled = true)
    }

    override suspend fun logout() {
        loggedInUser = null
    }

    override suspend fun getActiveSpeakerSessions(): List<ActiveSpeakerSession> = emptyList()
    override suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse =
        SpeakerNotesResponse(id = sid, key = "k1", title = "Demo", slides = emptyList())
    override suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse =
        SpeakerStatusResponse(id = sid, title = "Demo", page = 1, total = 10)
    override suspend fun getSpeakerSource(key: String): String? = null
    override suspend fun setSpeakerSource(key: String, sourceId: String) {}
    override suspend fun getDismissedUnmappedIds(): Set<String> = emptySet()
    override suspend fun addDismissedUnmappedId(sourceId: String) {}
    override suspend fun getSpeakerReadingMode(key: String, sourceId: String): Boolean = false
    override suspend fun setSpeakerReadingMode(key: String, sourceId: String, independent: Boolean) {}
    override suspend fun setBuiltinFontSp(sp: Float) {}
    override suspend fun ensureSpeakerPdfCachedPath(source: SpeakerSource, revision: Int): String = "/tmp/demo.pdf"
    override suspend fun ensureSpeakerHtmlCachedPath(source: SpeakerSource, revision: Int): String = "/tmp/demo.html"

    override suspend fun getReadingOverview(): ReadingOverviewResponse = ReadingOverviewResponse(
        categories = listOf(CategoryDto(id = "c1", name = "LLM")),
        papers = listOf(
            PaperDto(id = "p1", title = "Attention Is All You Need", categoryId = "c1", fileUrl = "/p1.pdf"),
            PaperDto(id = "p2", title = "Uncategorized Draft", categoryId = null, fileUrl = "/p2.pdf")
        )
    )

    override suspend fun isPaperOffline(paperId: String): Boolean = false
    override suspend fun cachePaperOfflinePath(paperId: String, fileUrl: String): String = "/tmp/$paperId.pdf"
    override suspend fun removePaperOffline(paperId: String) {}
    override suspend fun createCategory(name: String): CategoryDto = CategoryDto(id = "c_new", name = name)
    override suspend fun deleteCategory(categoryId: String): DeleteCategoryResponse = DeleteCategoryResponse(ok = true)
    override suspend fun reorderCategories(ids: List<String>, previous: List<String>): OkResponse = OkResponse(ok = true)
    override suspend fun classifyPaper(paperId: String, categoryId: String?, title: String?): OkResponse = OkResponse(ok = true)
    override suspend fun deletePaper(paperId: String): OkResponse = OkResponse(ok = true)

    override suspend fun getAgentCapabilities(): AgentCapabilitiesResponse = AgentCapabilitiesResponse()
    override suspend fun getAgentConversations(): List<AgentConversationSummary> = emptyList()
    override suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse =
        AgentDeleteResponse(deleted = true, conversationId = conversationId)
    override suspend fun getAgentTask(taskId: String): AgentTaskDto =
        AgentTaskDto(id = taskId, kind = "chat", state = "running", instruction = "hi", messageEntry = true)

    override suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse =
        AgentConversationDetailResponse(
            conversationId = taskId,
            title = "测试对话",
            latestTask = AgentTaskDto(id = taskId, kind = "chat", state = "running", instruction = "hi", messageEntry = true)
        )

    override suspend fun sendAgentMessage(
        instruction: String,
        operationId: String,
        conversationId: String?,
        papers: List<AgentPaperSelection>,
        annotations: List<AgentAnnotationSelection>,
        fileIds: List<String>,
        draftRevision: String?,
        slideId: String?,
        userAction: AgentUserActionPayload?,
        visualIntent: String?,
        researchLayout: String?,
        webSearch: Boolean,
        uiContext: AgentUiContextPayload?
    ): AgentTaskDto = AgentTaskDto(id = "task_kmp_1", kind = "chat", state = "running", instruction = instruction, messageEntry = true)

    override suspend fun cancelAgentTask(taskId: String): AgentTaskDto =
        AgentTaskDto(id = taskId, kind = "chat", state = "cancelled")

    override suspend fun retryAgentTask(taskId: String, operationId: String): AgentTaskDto =
        AgentTaskDto(id = taskId, kind = "chat", state = "running")

    override suspend fun getAgentFiles(): AgentFilesResponse = AgentFilesResponse()
    override suspend fun uploadAgentFilePath(localPath: String, displayFileName: String, mimeType: String?): AgentFileDto =
        AgentFileDto(id = "f1", name = displayFileName)

    override suspend fun deleteAgentFile(fileId: String): AgentDeleteResponse = AgentDeleteResponse(deleted = true)
    override suspend fun createDraftPreview(draftId: String): DeckPreviewResponse =
        DeckPreviewResponse(url = "/preview/$draftId")

    override suspend fun applyDraftHistory(draftId: String, direction: String, revision: String, operationId: String): JsonObject =
        JsonObject(emptyMap())

    override suspend fun exportDeckToPdfPath(isDraft: Boolean, targetId: String): String = "/tmp/$targetId.pdf"
    override suspend fun downloadAgentArtifactPath(url: String, fileName: String, keyHint: String): String = "/tmp/$fileName"

    override fun openAgentEventStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): CancellableStream {
        sseEmitter = onEvent
        return CancellableStream { sseEmitter = null }
    }

    override fun formatError(t: Throwable): String = t.message ?: "error"
    override fun parseApiError(t: Throwable): ParsedApiError = ParsedApiError(message = t.message ?: "error")
    override fun httpStatusCode(t: Throwable): Int? = null
}

@OptIn(ExperimentalCoroutinesApi::class)
class SharedDomainControllersTest {

    @Test
    fun loginAndLibraryControllersRunCrossPlatform() = runTest {
        val fake = FakeZhixuGateway()
        val login = LoginController(fake, this)
        advanceUntilIdle()
        assertEquals("https://zhixu.sangyong.site", login.uiState.value.serverUrl)
        assertEquals("sean", login.uiState.value.username)

        login.updatePassword("")
        var succeeded = false
        login.submitLogin { succeeded = true }
        assertFalse(succeeded)
        assertNotNull(login.uiState.value.error)

        login.updatePassword("secret")
        login.submitLogin { succeeded = true }
        advanceUntilIdle()
        assertTrue(succeeded)
        assertNull(login.uiState.value.error)

        val testDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val library = LibraryController(fake, this, computeDispatcher = testDispatcher)
        advanceUntilIdle()
        assertEquals(2, library.uiState.value.allPapers.size)
        library.selectCategory("c1")
        assertEquals(1, library.uiState.value.filteredPapers.size)
        assertEquals("Attention Is All You Need", library.uiState.value.filteredPapers.first().paper.title)
    }

    @Test
    fun agentCoordinatorStreamsDeltaAndSurfaceStatusInCommonTest() = runTest {
        val fake = FakeZhixuGateway()
        val coordinator = AgentSessionCoordinator(repo = fake, scope = backgroundScope)
        coordinator.setAgentScreenVisible(true)
        coordinator.updateComposerText("总结 Transformer 演进")
        coordinator.sendMessage()
        runCurrent()

        assertEquals("task_kmp_1", coordinator.uiState.value.latestTask?.id)
        val emit = fake.sseEmitter
        assertNotNull(emit)

        emit(AgentSseEvent.Delta(1, "第一段"))
        emit(AgentSseEvent.Delta(1, "重复忽略")) // Dedup by numeric event id
        emit(AgentSseEvent.Delta(2, "第二段"))
        emit(AgentSseEvent.SurfaceStatus(3, "task_kmp_1_research", "Timeline", "building", "正在整理时间轴…"))
        runCurrent()

        assertEquals("第一段第二段", coordinator.uiState.value.streamingReply)
        assertEquals("building", coordinator.uiState.value.liveSurfaceStatuses["task_kmp_1_research"]?.state)

        val surfacePayload = Json.parseToJsonElement(
            """{"id":4,"type":"createSurface","surfaceId":"task_kmp_1_research","catalogId":"zhixu.paper.v4","dataModel":{},"components":[]}"""
        ).jsonObject
        emit(AgentSseEvent.SurfaceUpdate(4, "task_kmp_1_research", "createSurface", surfacePayload))
        runCurrent()

        assertNull(coordinator.uiState.value.liveSurfaceStatuses["task_kmp_1_research"])
        assertNotNull(coordinator.uiState.value.liveSurfaces["task_kmp_1_research"])
    }

    @Test
    fun libraryControllerFiltersAndSortsPapers() = runTest {
        val fake = object : FakeZhixuGateway() {
            override suspend fun getReadingOverview(): ReadingOverviewResponse = ReadingOverviewResponse(
                categories = listOf(CategoryDto(id = "c1", name = "LLM")),
                papers = listOf(
                    PaperDto(
                        id = "p1",
                        title = "Zeta Paper",
                        categoryId = "c1",
                        fileUrl = "/p1.pdf",
                        created = 100.0,
                        noteCount = 2,
                        bookmarked = true,
                        reading = site.sangyong.zhixu.data.model.ReadingStateDto(page = 2, lastRead = 500.0)
                    ),
                    PaperDto(
                        id = "p2",
                        title = "Alpha Paper",
                        categoryId = "c1",
                        fileUrl = "/p2.pdf",
                        created = 300.0,
                        noteCount = 8,
                        bookmarked = false,
                        reading = site.sangyong.zhixu.data.model.ReadingStateDto(page = 1, lastRead = 200.0)
                    ),
                    PaperDto(
                        id = "p3",
                        title = "Beta Paper",
                        categoryId = null,
                        fileUrl = "/p3.pdf",
                        created = 200.0,
                        noteCount = 1,
                        bookmarked = true
                    )
                )
            )

            override suspend fun isPaperOffline(paperId: String): Boolean = paperId == "p2" || paperId == "p3"
        }
        val testDispatcher = kotlinx.coroutines.test.StandardTestDispatcher(testScheduler)
        val library = LibraryController(fake, this, computeDispatcher = testDispatcher)
        advanceUntilIdle()

        // Default RECENT_READ
        assertEquals(listOf("p1", "p2", "p3"), library.uiState.value.filteredPapers.map { it.paper.id })

        // NEWEST
        library.setSortMode(LibrarySortMode.NEWEST)
        assertEquals(listOf("p2", "p3", "p1"), library.uiState.value.filteredPapers.map { it.paper.id })

        // TITLE
        library.setSortMode(LibrarySortMode.TITLE)
        assertEquals(listOf("p2", "p3", "p1"), library.uiState.value.filteredPapers.map { it.paper.id })

        // MOST_NOTES
        library.setSortMode(LibrarySortMode.MOST_NOTES)
        assertEquals(listOf("p2", "p1", "p3"), library.uiState.value.filteredPapers.map { it.paper.id })

        // Offline filter
        library.toggleOnlyOffline()
        assertEquals(setOf("p2", "p3"), library.uiState.value.filteredPapers.map { it.paper.id }.toSet())

        // Offline + Bookmarked filter
        library.toggleOnlyBookmarked()
        assertEquals(listOf("p3"), library.uiState.value.filteredPapers.map { it.paper.id })

        // Clear all filters keeps sort mode
        library.clearAllFilters()
        assertEquals(3, library.uiState.value.filteredPapers.size)
        assertFalse(library.uiState.value.onlyOffline)
        assertFalse(library.uiState.value.onlyBookmarked)
    }
}
