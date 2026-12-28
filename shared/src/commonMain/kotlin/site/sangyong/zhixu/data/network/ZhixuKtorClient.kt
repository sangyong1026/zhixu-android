package site.sangyong.zhixu.data.network

import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.HttpResponseValidator
import io.ktor.client.plugins.ResponseException
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.delete
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.serialization.kotlinx.json.json
import io.ktor.utils.io.readUTF8Line
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import site.sangyong.zhixu.core.platform.createPlatformHttpClient
import site.sangyong.zhixu.data.model.ActiveSessionsResponse
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationsResponse
import site.sangyong.zhixu.data.model.AgentDeleteResponse
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentFilesResponse
import site.sangyong.zhixu.data.model.AgentRetryRequest
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AttachBundleSourceRequest
import site.sangyong.zhixu.data.model.AttachSourceResponse
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.CreateCategoryRequest
import site.sangyong.zhixu.data.model.CreateDraftResponse
import site.sangyong.zhixu.data.model.DeckHistoryRequest
import site.sangyong.zhixu.data.model.DeckPreviewResponse
import site.sangyong.zhixu.data.model.DeleteCategoryResponse
import site.sangyong.zhixu.data.model.LiteratureResponse
import site.sangyong.zhixu.data.model.LoginRequest
import site.sangyong.zhixu.data.model.LoginResponse
import site.sangyong.zhixu.data.model.MaterialDto
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.ReadingStateDto
import site.sangyong.zhixu.data.model.ReorderCategoriesRequest
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.data.model.SpeakerManageSourcesResponse
import site.sangyong.zhixu.data.model.StartSpeakerRequest
import site.sangyong.zhixu.data.model.StartSpeakerResponse
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.model.StudioResponse
import site.sangyong.zhixu.data.repository.ParsedApiError

class ZhixuHttpException(
    val statusCode: Int,
    val errorCode: String?,
    override val message: String
) : Exception(message)

/**
 * Cross-platform Ktor 3 client shared across Android, iOS (Darwin), and Desktop (OkHttp).
 */
class ZhixuKtorClient(
    private val baseUrlProvider: () -> String,
    private val csrfProvider: () -> String? = { null },
    private val cookieHeaderProvider: () -> String? = { null },
    cookiesStorage: CookiesStorage = AcceptAllCookiesStorage(),
    val json: Json = ZhixuSseParser.defaultJson
) {
    private val httpClient: HttpClient = createPlatformHttpClient {
        expectSuccess = true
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
        HttpResponseValidator {
            handleResponseExceptionWithRequest { cause, request ->
                if (cause is ResponseException) {
                    val status = cause.response.status.value
                    val bodyText = runCatching { cause.response.bodyAsText() }.getOrNull().orEmpty()
                    val parsed = parseErrorBody(bodyText)
                    val isLoginReq = request.url.encodedPath.endsWith("/api/login")
                    val msg = parsed?.first?.takeIf { it.isNotBlank() }
                        ?: when (status) {
                            401 -> if (isLoginReq) "账号或密码错误，请重新输入。" else "登录状态已失效，请重新登录。"
                            403 -> "请求验证已失效或无访问权限。"
                            404 -> "请求的资源不存在或已结束。"
                            else -> "请求失败（HTTP $status）"
                        }
                    throw ZhixuHttpException(status, parsed?.second, msg)
                }
            }
        }
    }

    private fun parseErrorBody(raw: String): Pair<String, String?>? {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("{")) return null
        return runCatching {
            val obj = json.parseToJsonElement(trimmed) as? JsonObject ?: return null
            val detailEl = obj["detail"]
            val detailObj = detailEl as? JsonObject
            val msg = detailObj?.get("message")?.jsonPrimitive?.contentOrNull
                ?: detailObj?.get("error")?.jsonPrimitive?.contentOrNull
                ?: (detailEl as? kotlinx.serialization.json.JsonPrimitive)?.contentOrNull
                ?: obj["error"]?.jsonPrimitive?.contentOrNull
                ?: obj["message"]?.jsonPrimitive?.contentOrNull
                ?: ""
            val code = obj["code"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: detailObj?.get("code")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            msg to code
        }.getOrNull()
    }

    fun originOf(rawUrl: String): String {
        val clean = normalizeBaseUrl(rawUrl)
        val schemeEnd = clean.indexOf("://")
        if (schemeEnd < 0) return clean
        val pathStart = clean.indexOf('/', schemeEnd + 3)
        return if (pathStart < 0) clean else clean.substring(0, pathStart)
    }

    fun normalizeBaseUrl(raw: String): String {
        val t = raw.trim().trimEnd('/')
        if (t.isEmpty()) return "https://zhixu.sangyong.site"
        return if (t.startsWith("http://") || t.startsWith("https://")) t else "https://$t"
    }

    fun resolveUrl(pathOrUrl: String): String {
        val trimmed = pathOrUrl.trim()
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
        val base = normalizeBaseUrl(baseUrlProvider())
        val cleanPath = if (trimmed.startsWith("/")) trimmed else "/$trimmed"
        return "$base$cleanPath"
    }

    private fun HttpRequestBuilder.applyWriteHeaders() {
        val origin = originOf(baseUrlProvider())
        header("Origin", origin)
        csrfProvider()?.takeIf { it.isNotBlank() }?.let { csrf ->
            header("X-CSRF-Token", csrf)
        }
    }

    suspend fun getSession(): SessionResponse =
        httpClient.get(resolveUrl("/api/session")).body()

    suspend fun login(request: LoginRequest): LoginResponse =
        httpClient.post(resolveUrl("/api/login")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun logout(): OkResponse =
        httpClient.post(resolveUrl("/api/logout")) {
            applyWriteHeaders()
        }.body()

    suspend fun getReadingOverview(): ReadingOverviewResponse =
        httpClient.get(resolveUrl("/api/reading")).body()

    suspend fun getReadingState(paperId: String): ReadingStateDto =
        httpClient.get(resolveUrl("/api/reading/$paperId")).body()

    suspend fun saveReadingState(paperId: String, request: SaveReadingRequest): ReadingStateDto =
        httpClient.put(resolveUrl("/api/reading/$paperId")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun getLiterature(): LiteratureResponse =
        httpClient.get(resolveUrl("/api/literature")).body()

    suspend fun createCategory(request: CreateCategoryRequest): CategoryDto =
        httpClient.post(resolveUrl("/api/literature/categories")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deleteCategory(categoryId: String): DeleteCategoryResponse =
        httpClient.delete(resolveUrl("/api/literature/categories/$categoryId")) {
            applyWriteHeaders()
        }.body()

    suspend fun reorderCategories(request: ReorderCategoriesRequest): OkResponse =
        httpClient.put(resolveUrl("/api/literature/categories/order")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun classifyLiteratureRaw(body: JsonObject): OkResponse =
        httpClient.post(resolveUrl("/api/literature/classify")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun deletePaper(paperId: String): OkResponse =
        httpClient.delete(resolveUrl("/api/literature/papers/$paperId")) {
            applyWriteHeaders()
        }.body()

    suspend fun getPaperAnnotations(paperId: String, mid: String = "library"): List<PaperAnnotationDto> =
        httpClient.get(resolveUrl("/api/materials/$mid/papers/$paperId/annotations")).body()

    suspend fun addPaperAnnotation(
        paperId: String,
        request: SaveAnnotationRequest,
        mid: String = "library"
    ): PaperAnnotationDto =
        httpClient.post(resolveUrl("/api/materials/$mid/papers/$paperId/annotations")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun updatePaperAnnotation(
        paperId: String,
        annotationId: String,
        request: SaveAnnotationRequest,
        mid: String = "library"
    ): PaperAnnotationDto =
        httpClient.put(resolveUrl("/api/materials/$mid/papers/$paperId/annotations/$annotationId")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deletePaperAnnotation(
        paperId: String,
        annotationId: String,
        mid: String = "library"
    ): OkResponse =
        httpClient.delete(resolveUrl("/api/materials/$mid/papers/$paperId/annotations/$annotationId")) {
            applyWriteHeaders()
        }.body()

    suspend fun getActiveSpeakerSessions(): ActiveSessionsResponse =
        httpClient.get(resolveUrl("/api/speaker/active")).body()

    suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse =
        httpClient.get(resolveUrl("/api/speaker/$sid/notes")).body()

    suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse =
        httpClient.get(resolveUrl("/api/speaker/$sid")).body()

    suspend fun startSpeakerSession(request: StartSpeakerRequest): StartSpeakerResponse =
        httpClient.post(resolveUrl("/api/speaker")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun endSpeakerSession(sid: String): OkResponse =
        httpClient.post(resolveUrl("/api/speaker/$sid/end")) {
            applyWriteHeaders()
        }.body()

    suspend fun getSpeakerManageSources(sid: String): SpeakerManageSourcesResponse =
        httpClient.get(resolveUrl("/api/speaker/$sid/sources")).body()

    suspend fun attachBundleSpeakerSource(sid: String, request: AttachBundleSourceRequest): AttachSourceResponse =
        httpClient.post(resolveUrl("/api/speaker/$sid/sources")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deleteSpeakerSource(sid: String, sourceId: String): OkResponse =
        httpClient.delete(resolveUrl("/api/speaker/$sid/sources/$sourceId")) {
            applyWriteHeaders()
        }.body()

    suspend fun getAgentCapabilities(): AgentCapabilitiesResponse =
        httpClient.get(resolveUrl("/api/agent/capabilities")).body()

    suspend fun getAgentConversations(): AgentConversationsResponse =
        httpClient.get(resolveUrl("/api/agent/conversations")).body()

    suspend fun getAgentTask(taskId: String): AgentTaskDto =
        httpClient.get(resolveUrl("/api/agent/tasks/$taskId")).body()

    suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse =
        httpClient.get(resolveUrl("/api/agent/tasks/$taskId/conversation")).body()

    suspend fun sendAgentMessage(body: JsonObject): AgentTaskDto =
        httpClient.post(resolveUrl("/api/agent/messages")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(body)
        }.body()

    suspend fun cancelAgentTask(taskId: String): AgentTaskDto =
        httpClient.post(resolveUrl("/api/agent/tasks/$taskId/cancel")) {
            applyWriteHeaders()
        }.body()

    suspend fun retryAgentTask(taskId: String, request: AgentRetryRequest): AgentTaskDto =
        httpClient.post(resolveUrl("/api/agent/tasks/$taskId/retry")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse =
        httpClient.delete(resolveUrl("/api/agent/conversations/$conversationId")) {
            applyWriteHeaders()
        }.body()

    suspend fun getAgentFiles(): AgentFilesResponse =
        httpClient.get(resolveUrl("/api/agent/files")).body()

    suspend fun uploadAgentFile(bytes: ByteArray, displayFileName: String, mimeType: String?): AgentFileDto {
        val safeName = displayFileName.replace("/", "_").replace("\\", "_").take(160).ifBlank { "upload.bin" }
        val resolvedMime = mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream"
        return httpClient.submitFormWithBinaryData(
            url = resolveUrl("/api/agent/files"),
            formData = formData {
                append(
                    key = "file",
                    value = bytes,
                    headers = Headers.build {
                        append(HttpHeaders.ContentType, resolvedMime)
                        append(HttpHeaders.ContentDisposition, "filename=\"$safeName\"")
                    }
                )
            }
        ) {
            applyWriteHeaders()
        }.body()
    }

    suspend fun getMaterials(): List<MaterialDto> =
        httpClient.get(resolveUrl("/api/materials")).body()

    suspend fun getStudio(): StudioResponse =
        httpClient.get(resolveUrl("/api/studio")).body()

    suspend fun deleteAgentFile(fileId: String): AgentDeleteResponse =
        httpClient.delete(resolveUrl("/api/agent/files/$fileId")) {
            applyWriteHeaders()
        }.body()

    suspend fun createDraftPreview(draftId: String): DeckPreviewResponse =
        httpClient.post(resolveUrl("/api/editor/decks/$draftId/preview")) {
            applyWriteHeaders()
        }.body()

    suspend fun createEmptyDraft(): CreateDraftResponse =
        httpClient.post(resolveUrl("/api/drafts")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody("{}")
        }.body()

    fun parseErrorMessageFromBody(statusCode: Int, rawBody: String): String {
        val parsed = parseErrorBody(rawBody)
        return parsed?.first?.takeIf { it.isNotBlank() }
            ?: when (statusCode) {
                401 -> "登录状态已失效，请重新登录。"
                403 -> "请求验证已失效或无访问权限。"
                404 -> "草稿不存在或已被删除。"
                409 -> "草稿状态已冲突，请重试。"
                413 -> "文件体积超过 200 MB 上限。"
                422 -> "文件格式不受支持或页数超过 150 页限制。"
                else -> "请求失败（HTTP $statusCode）"
            }
    }

    suspend fun applyDraftHistory(draftId: String, direction: String, request: DeckHistoryRequest): JsonObject =
        httpClient.post(resolveUrl("/api/editor/decks/$draftId/$direction")) {
            applyWriteHeaders()
            contentType(ContentType.Application.Json)
            setBody(request)
        }.body()

    suspend fun downloadBytes(pathOrUrl: String): ByteArray =
        httpClient.get(resolveUrl(pathOrUrl)).bodyAsBytes()

    /**
     * Multiplatform SSE stream consumer for `/api/agent/tasks/{taskId}/stream?after=<cursor>`.
     * Emits parsed [AgentSseEvent] values including `delta`, `reset`, `surface_status`, `a2ui`, and `complete`.
     */
    fun streamAgentTask(taskId: String, after: Int = 0): Flow<AgentSseEvent> = flow {
        httpClient.prepareGet(resolveUrl("/api/agent/tasks/$taskId/stream")) {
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

    fun formatThrowable(t: Throwable): String = when (t) {
        is ZhixuHttpException -> t.message
        else -> t.message?.takeIf { it.isNotBlank() } ?: "网络请求失败，请检查网络连接。"
    }

    fun parseApiError(t: Throwable): ParsedApiError = when (t) {
        is ZhixuHttpException -> ParsedApiError(
            httpStatus = t.statusCode,
            code = t.errorCode,
            message = t.message
        )
        else -> ParsedApiError(message = formatThrowable(t))
    }

    fun close() {
        httpClient.close()
    }
}
