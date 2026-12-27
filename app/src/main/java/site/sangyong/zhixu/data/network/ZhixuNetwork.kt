package site.sangyong.zhixu.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Cache
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.MediaType
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import okio.BufferedSink
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import site.sangyong.zhixu.data.model.AgentContextWindowDto
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.ApiErrorResponse
import site.sangyong.zhixu.data.model.CreateDraftResponse
import site.sangyong.zhixu.data.model.DraftUploadResponse
import site.sangyong.zhixu.data.prefs.AppPreferences
import site.sangyong.zhixu.data.prefs.StoredCookie
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

interface AuthStateStore {
    fun getBaseUrl(): String
    fun setBaseUrlSync(url: String)
    fun getCsrfToken(): String
    fun setCsrfTokenSync(token: String)
    fun getUsername(): String? = null
    fun setUsernameSync(username: String?) {}
    fun loadCookies(): List<StoredCookie>
    fun saveCookiesSync(cookies: List<StoredCookie>)
    fun clearAuthSync()
    fun notifyUnauthorized()
}

class PrefsAuthStateStore(
    private val prefs: AppPreferences,
    private val unauthorizedEvents: MutableSharedFlow<Unit>
) : AuthStateStore {
    private val bootstrap = runBlocking { prefs.loadAuthBootstrapSnapshot() }

    @Volatile
    private var cachedBaseUrl: String = bootstrap.baseUrl

    @Volatile
    private var cachedCsrf: String = bootstrap.csrfToken

    @Volatile
    private var cachedUsername: String? = bootstrap.username

    @Volatile
    private var initialCookies: List<StoredCookie>? = bootstrap.cookies

    override fun getBaseUrl(): String = cachedBaseUrl

    override fun setBaseUrlSync(url: String) {
        val norm = AppPreferences.normalizeBaseUrl(url)
        cachedBaseUrl = norm
        runBlocking { prefs.setBaseUrl(norm) }
    }

    override fun getCsrfToken(): String = cachedCsrf

    override fun setCsrfTokenSync(token: String) {
        cachedCsrf = token
        runBlocking { prefs.setCsrfToken(token) }
    }

    override fun getUsername(): String? = cachedUsername

    override fun setUsernameSync(username: String?) {
        cachedUsername = username
    }

    override fun loadCookies(): List<StoredCookie> {
        val preloaded = initialCookies
        if (preloaded != null) {
            initialCookies = null
            return preloaded
        }
        return runBlocking { prefs.getCookies() }
    }

    override fun saveCookiesSync(cookies: List<StoredCookie>) {
        runBlocking { prefs.saveCookies(cookies) }
    }

    override fun clearAuthSync() {
        cachedCsrf = ""
        cachedUsername = null
        initialCookies = null
        runBlocking { prefs.clearAuth() }
    }

    override fun notifyUnauthorized() {
        unauthorizedEvents.tryEmit(Unit)
    }
}

class InMemoryAuthStateStore(initialBaseUrl: String) : AuthStateStore {
    @Volatile
    private var baseUrl: String = AppPreferences.normalizeBaseUrl(initialBaseUrl)

    @Volatile
    private var csrf: String = ""

    @Volatile
    private var cookies: List<StoredCookie> = emptyList()

    var unauthorizedCount: Int = 0
        private set

    override fun getBaseUrl(): String = baseUrl
    override fun setBaseUrlSync(url: String) { baseUrl = AppPreferences.normalizeBaseUrl(url) }
    override fun getCsrfToken(): String = csrf
    override fun setCsrfTokenSync(token: String) { csrf = token }
    override fun loadCookies(): List<StoredCookie> = cookies
    override fun saveCookiesSync(cookies: List<StoredCookie>) { this.cookies = cookies }
    override fun clearAuthSync() {
        csrf = ""
        cookies = emptyList()
    }
    override fun notifyUnauthorized() { unauthorizedCount++ }
}

class PersistedCookieJar(private val store: AuthStateStore) : CookieJar {
    private val cache = ConcurrentHashMap<String, StoredCookie>()

    init {
        for (c in store.loadCookies()) {
            cache[keyOf(c.domain, c.path, c.name)] = c
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val now = System.currentTimeMillis()
        var changed = false
        for (c in cookies) {
            val k = keyOf(c.domain, c.path, c.name)
            if (c.expiresAt <= now || c.value.isEmpty()) {
                if (cache.remove(k) != null) changed = true
                if (c.name == "library_csrf") store.setCsrfTokenSync("")
            } else {
                cache[k] = StoredCookie(
                    name = c.name,
                    value = c.value,
                    domain = c.domain,
                    path = c.path,
                    expiresAt = c.expiresAt,
                    secure = c.secure,
                    httpOnly = c.httpOnly
                )
                changed = true
                if (c.name == "library_csrf") {
                    store.setCsrfTokenSync(c.value)
                }
            }
        }
        if (changed) {
            store.saveCookiesSync(cache.values.toList())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val now = System.currentTimeMillis()
        val expiredKeys = mutableListOf<String>()
        val matched = mutableListOf<Cookie>()
        for ((k, sc) in cache) {
            if (sc.expiresAt <= now) {
                expiredKeys.add(k)
                continue
            }
            if (url.host.equals(sc.domain, ignoreCase = true) || url.host.endsWith(".${sc.domain}", ignoreCase = true)) {
                if (url.encodedPath.startsWith(sc.path)) {
                    if (!sc.secure || url.isHttps) {
                        matched.add(
                            Cookie.Builder()
                                .name(sc.name)
                                .value(sc.value)
                                .domain(sc.domain)
                                .path(sc.path)
                                .expiresAt(sc.expiresAt)
                                .apply {
                                    if (sc.secure) secure()
                                    if (sc.httpOnly) httpOnly()
                                }
                                .build()
                        )
                    }
                }
            }
        }
        if (expiredKeys.isNotEmpty()) {
            expiredKeys.forEach { cache.remove(it) }
            store.saveCookiesSync(cache.values.toList())
        }
        return matched
    }

    fun hasValidSessionCookie(): Boolean {
        val now = System.currentTimeMillis()
        return cache.values.any { it.expiresAt > now && it.name != "library_csrf" && it.value.isNotEmpty() }
    }

    fun clearAll() {
        cache.clear()
        store.clearAuthSync()
    }

    fun currentCsrfCookie(host: String): String? =
        cache.values.firstOrNull {
            it.name == "library_csrf" &&
                (host.equals(it.domain, ignoreCase = true) || host.endsWith(".${it.domain}", ignoreCase = true)) &&
                it.expiresAt > System.currentTimeMillis()
        }?.value

    private fun keyOf(domain: String, path: String, name: String): String = "${domain.lowercase()}|$path|$name"
}

class DynamicBaseUrlInterceptor(private val store: AuthStateStore) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val target = AppPreferences.normalizeBaseUrl(store.getBaseUrl()).toHttpUrlOrNull()
            ?: return chain.proceed(original)

        val rewrittenUrl = original.url.newBuilder()
            .scheme(target.scheme)
            .host(target.host)
            .port(target.port)
            .build()

        return chain.proceed(original.newBuilder().url(rewrittenUrl).build())
    }
}

class OriginAndCsrfInterceptor(
    private val store: AuthStateStore,
    private val cookieJar: PersistedCookieJar
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val method = request.method.uppercase()
        val builder = request.newBuilder()

        if (method in setOf("POST", "PUT", "PATCH", "DELETE")) {
            val origin = AppPreferences.originOf(store.getBaseUrl())
            val csrf = store.getCsrfToken().ifEmpty {
                cookieJar.currentCsrfCookie(request.url.host).orEmpty()
            }
            builder.header("Origin", origin)
            if (csrf.isNotEmpty()) {
                builder.header("X-CSRF-Token", csrf)
            }
        }

        val response = chain.proceed(builder.build())
        val path = request.url.encodedPath
        if (response.code == 401 && path != "/api/session" && path != "/api/login") {
            store.notifyUnauthorized()
        }
        return response
    }
}

class ZhixuNetworkClient(
    val authStore: AuthStateStore,
    cacheDir: File? = null
) {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val cookieJar = PersistedCookieJar(authStore)

    private val unauthorizedMutable = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val unauthorizedEvents: SharedFlow<Unit> = unauthorizedMutable.asSharedFlow()

    val okHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectionPool(ConnectionPool(8, 5, TimeUnit.MINUTES))
        .retryOnConnectionFailure(true)
        .apply {
            if (cacheDir != null) {
                cache(Cache(File(cacheDir, "http_cache"), 50L * 1024L * 1024L))
            }
        }
        .addInterceptor(DynamicBaseUrlInterceptor(authStore))
        .addInterceptor(OriginAndCsrfInterceptor(authStore, cookieJar))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(45, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val sseOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .readTimeout(0, TimeUnit.SECONDS)
        .build()

    private val longUploadOkHttpClient: OkHttpClient = okHttpClient.newBuilder()
        .writeTimeout(10, TimeUnit.MINUTES)
        .readTimeout(3, TimeUnit.MINUTES)
        .build()

    private val retrofit: Retrofit = Retrofit.Builder()
        .baseUrl("https://zhixu.sangyong.site/")
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    val api: ZhixuApi = retrofit.create(ZhixuApi::class.java)

    private val longUploadApi: ZhixuApi = retrofit.newBuilder()
        .client(longUploadOkHttpClient)
        .build()
        .create(ZhixuApi::class.java)

    suspend fun downloadToFile(relativeOrFullUrl: String, destFile: File): File =
        downloadToFileWithProgress(relativeOrFullUrl, destFile) { _, _ -> }

    suspend fun downloadToFileWithProgress(
        relativeOrFullUrl: String,
        destFile: File,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File = withContext(Dispatchers.IO) {
        val response = api.streamUrl(relativeOrFullUrl)
        if (!response.isSuccessful) {
            val errMsg = response.errorBody()?.string()?.let { parseDetailFromJson(it) }
                ?: "下载失败（HTTP ${response.code()}）"
            throw IOException(errMsg)
        }
        val body = response.body() ?: throw IOException("响应内容为空")
        val totalBytes = body.contentLength()
        destFile.parentFile?.mkdirs()
        val temp = File(destFile.parentFile, "${destFile.name}.part")
        var copied = 0L
        val buffer = ByteArray(16 * 1024)
        body.byteStream().use { input ->
            temp.outputStream().use { output ->
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    output.write(buffer, 0, read)
                    copied += read
                    onProgress(copied, totalBytes)
                }
            }
        }
        if (destFile.exists()) destFile.delete()
        if (!temp.renameTo(destFile)) {
            temp.copyTo(destFile, overwrite = true)
            temp.delete()
        }
        destFile
    }

    suspend fun uploadPdfFile(file: File, displayFileName: String, categoryId: String?): site.sangyong.zhixu.data.model.UploadPaperResponse {
        val safeName = displayFileName.replace("/", "_").replace("\\", "_").let {
            if (it.lowercase().endsWith(".pdf")) it else "$it.pdf"
        }
        val reqBody = file.asRequestBody("application/pdf".toMediaType())
        val part = MultipartBody.Part.createFormData("file", safeName, reqBody)
        return api.uploadLiteraturePdf(file = part, categoryId = categoryId?.takeIf { it.isNotBlank() })
    }

    suspend fun uploadAgentFile(file: File, displayFileName: String, mimeType: String?): AgentFileDto {
        val safeName = displayFileName.replace("/", "_").replace("\\", "_").take(160)
        val dot = safeName.lastIndexOf('.')
        val ext = if (dot >= 0) safeName.substring(dot).lowercase() else ""
        require(ext in AGENT_ALLOWED_EXTENSIONS) {
            "暂不支持该文件格式，支持 PDF、Word、Excel、CSV、TSV、TXT、Markdown、JSON、ZIP、Python 与常见图片。"
        }
        require(file.length() <= AGENT_MAX_FILE_BYTES) { "单个附件大小不能超过 10 MB。" }
        val mediaType = (mimeType?.takeIf { it.isNotBlank() } ?: "application/octet-stream").toMediaType()
        val part = MultipartBody.Part.createFormData("file", safeName, file.asRequestBody(mediaType))
        return api.uploadAgentFile(part)
    }

    suspend fun createEmptyDraft(): CreateDraftResponse =
        api.createDraft(JsonObject(emptyMap()))

    suspend fun uploadDraftFile(
        draftId: String,
        file: File,
        displayFileName: String,
        mimeType: String?,
        presentation: Boolean,
        onUploadProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): DraftUploadResponse = withContext(Dispatchers.IO) {
        val safeName = displayFileName.replace("/", "_").replace("\\", "_").take(160).ifBlank {
            if (presentation) "presentation.pdf" else "attachment.bin"
        }
        val sizeBytes = file.length()
        if (presentation) {
            validatePresentationImportFile(safeName, sizeBytes)?.let { throw IllegalArgumentException(it) }
        } else {
            require(sizeBytes > 0L) { "所选文件为空，无法上传。" }
            require(sizeBytes <= PRESENTATION_MAX_UPLOAD_BYTES) { "单个文件大小不能超过 200 MB。" }
        }
        val inferredMime = mimeType?.takeIf { it.isNotBlank() } ?: when {
            safeName.lowercase().endsWith(".pdf") -> "application/pdf"
            safeName.lowercase().endsWith(".ppt") -> "application/vnd.ms-powerpoint"
            safeName.lowercase().endsWith(".pptx") -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            else -> "application/octet-stream"
        }
        val reqBody = ProgressFileRequestBody(
            file = file,
            mediaType = inferredMime.toMediaType(),
            onProgress = onUploadProgress
        )
        val part = MultipartBody.Part.createFormData("file", safeName, reqBody)
        longUploadApi.uploadDraftFile(draftId = draftId, file = part, presentation = presentation)
    }

    fun openAgentStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): EventSource {
        val url = AppPreferences.normalizeBaseUrl(authStore.getBaseUrl()).toHttpUrl()
            .newBuilder().encodedPath("/api/agent/tasks")
            .addPathSegment(taskId).addPathSegment("stream")
            .addQueryParameter("after", after.toString()).build()
        val requestBuilder = Request.Builder()
            .url(url)
            .header("Accept", "text/event-stream")
        if (after > 0) {
            requestBuilder.header("Last-Event-ID", after.toString())
        }
        val request = requestBuilder.build()
        return EventSources.createFactory(sseOkHttpClient).newEventSource(
            request,
            object : EventSourceListener() {
                override fun onEvent(
                    eventSource: EventSource,
                    id: String?,
                    type: String?,
                    data: String
                ) {
                    parseSsePayload(type, data, id)?.let(onEvent)
                }

                override fun onClosed(eventSource: EventSource) {
                    onClosed()
                }

                override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
                    onFailure(t ?: response?.let { IOException("连接中断（HTTP ${it.code}）") })
                }
            }
        )
    }

    internal fun parseSsePayload(type: String?, data: String, sseId: String? = null): AgentSseEvent? =
        ZhixuSseParser.parsePayload(type = type, data = data, sseId = sseId, json = json)

    data class FormattedApiError(
        val message: String,
        val code: String? = null,
        val httpStatus: Int? = null
    )

    fun parseApiError(error: Throwable): FormattedApiError {
        return when (error) {
            is HttpException -> {
                val httpStatus = error.code()
                val raw = runCatching { error.response()?.errorBody()?.string() }.getOrNull()
                val parsed = raw?.let { parseErrorBody(it) }
                val code = parsed?.second?.takeIf { it.isNotBlank() }
                val fallbackByCode = when (code) {
                    "invalid_user_action" -> "选项填写有误，请核对后再提交。"
                    "action_source_not_found" -> "找不到这张表单，请刷新对话。"
                    "action_stale" -> "对话已继续，请刷新后查看最新消息。"
                    "action_already_submitted" -> "这张表单已提交，请查看后续回复。"
                    "operation_conflict" -> "这次操作编号已使用，请重新提交。"
                    "action_unavailable" -> "当前版本暂无法提交这张表单。"
                    "web_search_unavailable" -> "当前联网搜索服务暂不可用，可关闭联网搜索后重新发送。"
                    "invalid_ui_context" -> "选中项参数无效，请重新选择后再发送。"
                    "ui_context_source_not_found" -> "引用的卡片或会话已无法访问，请刷新历史或移除引用后重发。"
                    "ui_context_stale" -> "选中的内容已更新，请重新加载卡片后再选择。"
                    "ui_context_unavailable" -> "当前服务暂未开启选中项追问，可移除引用后直接发送。"
                    else -> null
                }
                val fallbackByStatus = when (httpStatus) {
                    401 -> "登录状态已失效，请重新登录。"
                    403 -> "请求验证已失效或无访问权限。"
                    404 -> "目标内容不存在或已结束。"
                    409 -> "内容状态已变化，请刷新重试。"
                    410 -> "演示版本已更新，请在电脑重新开启。"
                    413 -> "文件大小超出服务器限制。"
                    429 -> "当前任务数量已达上限，请稍后再试。"
                    else -> "请求失败（HTTP $httpStatus）。"
                }
                FormattedApiError(
                    message = parsed?.first?.takeIf { it.isNotBlank() } ?: fallbackByCode ?: fallbackByStatus,
                    code = code,
                    httpStatus = httpStatus
                )
            }
            is IOException -> FormattedApiError(
                message = error.message?.takeIf { it.isNotBlank() } ?: "网络连接不可用，请检查服务器地址或网络。"
            )
            else -> FormattedApiError(
                message = error.message ?: "操作失败，请稍后重试。"
            )
        }
    }

    fun formatThrowable(error: Throwable): String = parseApiError(error).message

    companion object {
        const val AGENT_MAX_FILE_BYTES: Long = 10L * 1024L * 1024L
        const val PRESENTATION_MAX_UPLOAD_BYTES: Long = 200L * 1024L * 1024L
        val AGENT_ALLOWED_EXTENSIONS: Set<String> = setOf(
            ".pdf", ".docx", ".xlsx", ".csv", ".tsv", ".txt", ".md", ".json",
            ".zip", ".py", ".png", ".jpg", ".jpeg", ".webp", ".pptx"
        )
        val PRESENTATION_IMPORT_EXTENSIONS: Set<String> = setOf(".pdf", ".ppt", ".pptx")

        fun isSupportedPresentationImportFile(displayFileName: String): Boolean {
            val dot = displayFileName.lastIndexOf('.')
            val ext = if (dot >= 0) displayFileName.substring(dot).lowercase() else ""
            return ext in PRESENTATION_IMPORT_EXTENSIONS
        }

        fun validatePresentationImportFile(displayFileName: String, sizeBytes: Long): String? {
            if (!isSupportedPresentationImportFile(displayFileName)) {
                return "仅支持导入 .pdf、.ppt 或 .pptx 文件。"
            }
            if (sizeBytes <= 0L) {
                return "所选文件为空，请重新选择。"
            }
            if (sizeBytes > PRESENTATION_MAX_UPLOAD_BYTES) {
                return "文件大小超过 200 MB 上限，请压缩或拆分后再上传。"
            }
            return null
        }
    }

    private fun parseDetailFromJson(raw: String): String? = parseErrorBody(raw)?.first

    private fun parseErrorBody(raw: String): Pair<String?, String?>? {
        return runCatching {
            val parsed = json.decodeFromString<ApiErrorResponse>(raw)
            val el = parsed.detail
            val obj = el as? JsonObject
            val detail = if (obj != null) {
                obj["message"]?.jsonPrimitive?.contentOrNull
            } else {
                el?.jsonPrimitive?.contentOrNull
            }
            val code = parsed.code?.takeIf { it.isNotBlank() }
                ?: obj?.get("code")?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            detail to code
        }.getOrNull()
    }
}

private class ProgressFileRequestBody(
    private val file: File,
    private val mediaType: MediaType,
    private val onProgress: (bytesWritten: Long, totalBytes: Long) -> Unit
) : RequestBody() {
    override fun contentType(): MediaType = mediaType

    override fun contentLength(): Long = file.length()

    override fun writeTo(sink: BufferedSink) {
        val total = file.length().coerceAtLeast(1L)
        val buffer = ByteArray(64 * 1024)
        var written = 0L
        var lastReported = 0L
        file.inputStream().use { input ->
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                sink.write(buffer, 0, read)
                written += read
                if (written - lastReported >= 128L * 1024L || written >= total) {
                    lastReported = written
                    onProgress(written, total)
                }
            }
        }
        if (lastReported < written) {
            onProgress(written, total)
        }
    }
}
