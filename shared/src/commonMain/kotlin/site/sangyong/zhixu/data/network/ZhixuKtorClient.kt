package site.sangyong.zhixu.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.delete
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import site.sangyong.zhixu.core.platform.createPlatformHttpClientEngine
import site.sangyong.zhixu.data.model.ActiveSessionsResponse
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationsResponse
import site.sangyong.zhixu.data.model.AgentDeleteResponse
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.LiteratureResponse
import site.sangyong.zhixu.data.model.LoginRequest
import site.sangyong.zhixu.data.model.LoginResponse
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerStatusResponse

/**
 * Cross-platform Ktor 3 client shared across Android, iOS (Darwin), and Desktop (OkHttp).
 * Ready for Phase 3 iOS/Desktop clients and progressive migration from Android Retrofit/OkHttp.
 */
class ZhixuKtorClient(
    private val baseUrlProvider: () -> String,
    private val cookieHeaderProvider: () -> String? = { null },
    cookiesStorage: CookiesStorage = AcceptAllCookiesStorage(),
    val json: Json = ZhixuSseParser.defaultJson
) {
    private val httpClient: HttpClient = HttpClient(createPlatformHttpClientEngine()) {
        install(ContentNegotiation) {
            json(json)
        }
        install(HttpCookies) {
            storage = cookiesStorage
        }
        defaultRequest {
            cookieHeaderProvider()?.takeIf { it.isNotBlank() }?.let { raw ->
                header(HttpHeaders.Cookie, raw)
            }
        }
    }

    private fun url(path: String): String {
        val base = baseUrlProvider().trim().trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return "$base$cleanPath"
    }

    suspend fun getSession(): SessionResponse =
        httpClient.get(url("/api/session")).body()

    suspend fun login(request: LoginRequest): LoginResponse =
        httpClient.post(url("/api/login")) {
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun logout(): OkResponse =
        httpClient.post(url("/api/logout")).body()

    suspend fun getLiterature(): LiteratureResponse =
        httpClient.get(url("/api/literature")).body()

    suspend fun getActiveSpeakerSessions(): ActiveSessionsResponse =
        httpClient.get(url("/api/speaker/active")).body()

    suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse =
        httpClient.get(url("/api/speaker/$sid/notes")).body()

    suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse =
        httpClient.get(url("/api/speaker/$sid")).body()

    suspend fun getAgentCapabilities(): AgentCapabilitiesResponse =
        httpClient.get(url("/api/agent/capabilities")).body()

    suspend fun getAgentConversations(): AgentConversationsResponse =
        httpClient.get(url("/api/agent/conversations")).body()

    suspend fun getAgentTask(taskId: String): AgentTaskDto =
        httpClient.get(url("/api/agent/tasks/$taskId")).body()

    suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse =
        httpClient.get(url("/api/agent/tasks/$taskId/conversation")).body()

    suspend fun sendAgentMessage(body: JsonObject): AgentTaskDto =
        httpClient.post(url("/api/agent/messages")) {
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun cancelAgentTask(taskId: String): AgentTaskDto =
        httpClient.post(url("/api/agent/tasks/$taskId/cancel")).body()

    suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse =
        httpClient.delete(url("/api/agent/conversations/$conversationId")).body()

    /**
     * Multiplatform SSE stream consumer for `/api/agent/tasks/{taskId}/stream?after=<cursor>`.
     * Emits parsed [AgentSseEvent] values including `delta`, `reset`, `surface_status`, `a2ui`, and `complete`.
     */
    fun streamAgentTask(taskId: String, after: Int = 0): Flow<AgentSseEvent> = flow {
        httpClient.prepareGet(url("/api/agent/tasks/$taskId/stream")) {
            parameter("after", after)
            header(HttpHeaders.Accept, "text/event-stream")
            if (after > 0) {
                header("Last-Event-ID", after.toString())
            }
        }.execute { response ->
            val channel = response.bodyAsChannel()
            var eventId: String? = null
            var eventType: String? = null
            val dataLines = mutableListOf<String>()

            suspend fun dispatchIfPresent() {
                if (dataLines.isNotEmpty()) {
                    val payload = dataLines.joinToString("\n")
                    ZhixuSseParser.parsePayload(eventType, payload, eventId, json)?.let { emit(it) }
                }
                eventId = null
                eventType = null
                dataLines.clear()
            }

            while (!channel.isClosedForRead) {
                val line = channel.readUTF8Line() ?: break
                when {
                    line.isEmpty() -> dispatchIfPresent()
                    line.startsWith(":") -> Unit // SSE comment / heartbeat
                    line.startsWith("id:") -> eventId = line.substringAfter(':').trim()
                    line.startsWith("event:") -> eventType = line.substringAfter(':').trim()
                    line.startsWith("data:") -> dataLines.add(line.substringAfter(':').trimStart())
                }
            }
            dispatchIfPresent()
        }
    }

    fun close() {
        httpClient.close()
    }
}
