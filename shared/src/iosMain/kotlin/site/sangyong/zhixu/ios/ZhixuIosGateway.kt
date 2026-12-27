@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package site.sangyong.zhixu.ios

import io.ktor.client.plugins.cookies.CookiesStorage
import io.ktor.http.Cookie
import io.ktor.http.Url
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import platform.Foundation.NSCachesDirectory
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSURL
import platform.Foundation.NSUserDefaults
import platform.Foundation.NSUserDomainMask
import platform.Foundation.dataWithBytes
import platform.Foundation.dataWithContentsOfFile
import platform.Foundation.writeToFile
import platform.posix.memcpy
import site.sangyong.zhixu.core.util.currentEpochMillis
import site.sangyong.zhixu.data.model.ActiveSpeakerSession
import site.sangyong.zhixu.data.model.AgentAnnotationSelection
import site.sangyong.zhixu.data.model.AgentCapabilitiesResponse
import site.sangyong.zhixu.data.model.AgentConversationDetailResponse
import site.sangyong.zhixu.data.model.AgentConversationSummary
import site.sangyong.zhixu.data.model.AgentDeleteResponse
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.model.AgentFilesResponse
import site.sangyong.zhixu.data.model.AgentMessagePayloadBuilder
import site.sangyong.zhixu.data.model.AgentPaperSelection
import site.sangyong.zhixu.data.model.AgentRetryRequest
import site.sangyong.zhixu.data.model.AgentSseEvent
import site.sangyong.zhixu.data.model.AgentTaskDto
import site.sangyong.zhixu.data.model.AgentUiContextPayload
import site.sangyong.zhixu.data.model.AgentUserActionPayload
import site.sangyong.zhixu.data.model.AttachBundleSourceRequest
import site.sangyong.zhixu.data.model.CategoryDto
import site.sangyong.zhixu.data.model.CreateCategoryRequest
import site.sangyong.zhixu.data.model.CreateDraftResponse
import site.sangyong.zhixu.data.model.DeckHistoryRequest
import site.sangyong.zhixu.data.model.DeckPreviewResponse
import site.sangyong.zhixu.data.model.DeleteCategoryResponse
import site.sangyong.zhixu.data.model.LoginRequest
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.ReorderCategoriesRequest
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.model.StartSpeakerRequest
import site.sangyong.zhixu.data.model.StartSpeakerResponse
import site.sangyong.zhixu.data.network.ZhixuHttpException
import site.sangyong.zhixu.data.network.ZhixuKtorClient
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.data.prefs.AppThemeMode
import site.sangyong.zhixu.data.prefs.PdfColorFilterMode
import site.sangyong.zhixu.data.prefs.PdfPagingMode
import site.sangyong.zhixu.data.prefs.normalizeHighlightColor
import site.sangyong.zhixu.data.repository.CancellableStream
import site.sangyong.zhixu.data.repository.ParsedApiError
import site.sangyong.zhixu.data.repository.ZHIXU_DEFAULT_BASE_URL
import site.sangyong.zhixu.data.repository.ZhixuGateway

@Serializable
private data class IosStoredCookie(
    val name: String,
    val value: String,
    val domain: String,
    val path: String = "/"
)

private class IosPersistedCookieStorage(
    private val defaults: NSUserDefaults,
    private val onCsrfUpdated: (String) -> Unit
) : CookiesStorage {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }
    private val cookies = mutableMapOf<String, IosStoredCookie>()

    init {
        val raw = defaults.stringForKey(KEY_COOKIES)
        if (!raw.isNullOrBlank()) {
            runCatching {
                json.decodeFromString<List<IosStoredCookie>>(raw).forEach { c ->
                    cookies[keyOf(c.domain, c.path, c.name)] = c
                }
            }
        }
    }

    private fun keyOf(domain: String, path: String, name: String): String =
        "${domain.lowercase()}|$path|$name"

    private fun persistLocked() {
        val encoded = json.encodeToString(cookies.values.toList())
        defaults.setObject(encoded, forKey = KEY_COOKIES)
    }

    override suspend fun get(requestUrl: Url): List<Cookie> = mutex.withLock {
        val host = requestUrl.host.lowercase()
        val reqPath = requestUrl.encodedPath.ifEmpty { "/" }
        cookies.values.filter { c ->
            val dom = c.domain.lowercase().trimStart('.')
            val hostMatch = dom.isEmpty() || host == dom || host.endsWith(".$dom")
            val pathMatch = reqPath.startsWith(c.path.ifEmpty { "/" })
            hostMatch && pathMatch
        }.map { c ->
            Cookie(
                name = c.name,
                value = c.value,
                domain = c.domain.ifEmpty { null },
                path = c.path.ifEmpty { "/" }
            )
        }
    }

    override suspend fun addCookie(requestUrl: Url, cookie: Cookie) = mutex.withLock {
        val domain = cookie.domain?.trimStart('.')?.ifBlank { requestUrl.host } ?: requestUrl.host
        val path = cookie.path?.ifBlank { "/" } ?: "/"
        val key = keyOf(domain, path, cookie.name)
        val expired = (cookie.maxAge != null && cookie.maxAge!! <= 0) || cookie.value.isEmpty()
        if (expired) {
            cookies.remove(key)
            if (cookie.name == "library_csrf") onCsrfUpdated("")
        } else {
            cookies[key] = IosStoredCookie(
                name = cookie.name,
                value = cookie.value,
                domain = domain,
                path = path
            )
            if (cookie.name == "library_csrf") onCsrfUpdated(cookie.value)
        }
        persistLocked()
    }

    suspend fun clearAll() = mutex.withLock {
        cookies.clear()
        defaults.removeObjectForKey(KEY_COOKIES)
    }

    suspend fun snapshotAll(): List<IosCookieSnapshot> = mutex.withLock {
        cookies.values.map { c ->
            IosCookieSnapshot(
                name = c.name,
                value = c.value,
                domain = c.domain,
                path = c.path
            )
        }
    }

    fun hasSavedSessionCookie(): Boolean = cookies.isNotEmpty()

    override fun close() {}

    companion object {
        private const val KEY_COOKIES = "zhixu_ios_cookies_v1"
    }
}

data class IosCookieSnapshot(
    val name: String,
    val value: String,
    val domain: String,
    val path: String
)

class ZhixuIosGateway : ZhixuGateway {
    private val defaults = NSUserDefaults.standardUserDefaults
    private val sseScope = CoroutineScope(SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, _ -> })
    private val snapshotJson = Json { ignoreUnknownKeys = true }
    private val overviewMutex = Mutex()
    private var cachedOverview: ReadingOverviewResponse? = null
    private var cachedOverviewAtMs: Long = 0L
    private var inFlightOverview: CompletableDeferred<ReadingOverviewResponse>? = null
    private val offlineIndexMutex = Mutex()
    private var offlinePaperIds: MutableSet<String>? = null

    private var cachedBaseUrl: String = defaults.stringForKey(KEY_BASE_URL)
        ?.takeIf { it.isNotBlank() && it != "https://www.sangyong.site" }
        ?: ZHIXU_DEFAULT_BASE_URL.also { defaults.setObject(it, forKey = KEY_BASE_URL) }

    val currentBaseUrl: String get() = cachedBaseUrl
    private var cachedCsrf: String = defaults.stringForKey(KEY_CSRF).orEmpty()

    private val cookieStorage = IosPersistedCookieStorage(defaults) { csrf ->
        cachedCsrf = csrf
        defaults.setObject(csrf, forKey = KEY_CSRF)
    }

    val client: ZhixuKtorClient = ZhixuKtorClient(
        baseUrlProvider = { cachedBaseUrl },
        csrfProvider = { cachedCsrf },
        cookiesStorage = cookieStorage
    )

    private fun readBoolDefaultTrue(key: String): Boolean =
        if (defaults.objectForKey(key) == null) true else defaults.boolForKey(key)

    private fun loadInitialThemeMode(): AppThemeMode {
        val raw = defaults.stringForKey(KEY_THEME_MODE)
        if (!raw.isNullOrBlank()) return AppThemeMode.fromKey(raw)
        if (defaults.objectForKey(KEY_DARK_THEME) != null) {
            return if (defaults.boolForKey(KEY_DARK_THEME)) AppThemeMode.DARK else AppThemeMode.LIGHT
        }
        return AppThemeMode.SYSTEM
    }

    private fun loadInitialFontSp(): Float =
        defaults.doubleForKey(KEY_FONT_SP).toFloat().takeIf { it in 14f..28f } ?: 19f

    private val _builtinFontSp = MutableStateFlow(loadInitialFontSp())
    override val builtinFontSpFlow: Flow<Float> = _builtinFontSp.asStateFlow()

    private val _appSettings = MutableStateFlow(
        AppSettings(
            themeMode = loadInitialThemeMode(),
            pdfColorFilterMode = PdfColorFilterMode.fromKey(defaults.stringForKey(KEY_PDF_FILTER)),
            pdfPagingMode = PdfPagingMode.fromKey(defaults.stringForKey(KEY_PDF_PAGING)),
            defaultHighlightColor = normalizeHighlightColor(defaults.stringForKey(KEY_HIGHLIGHT_COLOR)),
            keepScreenOn = readBoolDefaultTrue(KEY_KEEP_SCREEN_ON),
            speakerAutoCollapse = readBoolDefaultTrue(KEY_SPEAKER_AUTO_COLLAPSE),
            builtinFontSp = _builtinFontSp.value,
            notifyAgentResult = readBoolDefaultTrue(KEY_NOTIFY_AGENT),
            notifySpeakerLive = readBoolDefaultTrue(KEY_NOTIFY_SPEAKER)
        )
    )
    val appSettingsStateFlow: StateFlow<AppSettings> = _appSettings.asStateFlow()
    override val appSettingsFlow: Flow<AppSettings> = appSettingsStateFlow

    val darkThemeFlow: StateFlow<Boolean> = MutableStateFlow(_appSettings.value.themeMode == AppThemeMode.DARK).also { flow ->
        sseScope.launch {
            _appSettings.collect { s -> flow.value = (s.themeMode == AppThemeMode.DARK) }
        }
    }

    fun setThemeMode(mode: AppThemeMode) {
        defaults.setObject(mode.key, forKey = KEY_THEME_MODE)
        defaults.setBool(mode == AppThemeMode.DARK, forKey = KEY_DARK_THEME)
        _appSettings.value = _appSettings.value.copy(themeMode = mode)
    }

    fun setDarkTheme(enabled: Boolean) {
        setThemeMode(if (enabled) AppThemeMode.DARK else AppThemeMode.LIGHT)
    }

    fun setPdfPagingMode(mode: PdfPagingMode) {
        defaults.setObject(mode.key, forKey = KEY_PDF_PAGING)
        _appSettings.value = _appSettings.value.copy(pdfPagingMode = mode)
    }

    fun setPdfColorFilterMode(mode: PdfColorFilterMode) {
        defaults.setObject(mode.key, forKey = KEY_PDF_FILTER)
        _appSettings.value = _appSettings.value.copy(pdfColorFilterMode = mode)
    }

    fun setDefaultHighlightColor(color: String) {
        val norm = normalizeHighlightColor(color)
        defaults.setObject(norm, forKey = KEY_HIGHLIGHT_COLOR)
        _appSettings.value = _appSettings.value.copy(defaultHighlightColor = norm)
    }

    fun setKeepScreenOn(enabled: Boolean) {
        defaults.setBool(enabled, forKey = KEY_KEEP_SCREEN_ON)
        _appSettings.value = _appSettings.value.copy(keepScreenOn = enabled)
    }

    fun setSpeakerAutoCollapse(enabled: Boolean) {
        defaults.setBool(enabled, forKey = KEY_SPEAKER_AUTO_COLLAPSE)
        _appSettings.value = _appSettings.value.copy(speakerAutoCollapse = enabled)
    }

    fun setNotifyAgentResult(enabled: Boolean) {
        defaults.setBool(enabled, forKey = KEY_NOTIFY_AGENT)
        _appSettings.value = _appSettings.value.copy(notifyAgentResult = enabled)
    }

    fun setNotifySpeakerLive(enabled: Boolean) {
        defaults.setBool(enabled, forKey = KEY_NOTIFY_SPEAKER)
        _appSettings.value = _appSettings.value.copy(notifySpeakerLive = enabled)
    }

    fun clearDismissedUnmappedIds() {
        defaults.removeObjectForKey(KEY_DISMISSED_UNMAPPED)
    }

    private fun cachesSubdir(name: String): String {
        val fm = NSFileManager.defaultManager
        val baseUrl = fm.URLsForDirectory(NSCachesDirectory, NSUserDomainMask).firstOrNull() as? NSURL
        val basePath = baseUrl?.path ?: "/tmp"
        val dir = "$basePath/zhixu_ios/$name"
        fm.createDirectoryAtPath(dir, withIntermediateDirectories = true, attributes = null, error = null)
        return dir
    }

    private fun writeBytesToPath(path: String, bytes: ByteArray) {
        val nsData = if (bytes.isEmpty()) {
            NSData()
        } else {
            bytes.usePinned { pinned ->
                NSData.dataWithBytes(pinned.addressOf(0), bytes.size.toULong())
            }
        }
        nsData.writeToFile(path, atomically = true)
    }

    private fun fileExistsAndNonEmpty(path: String): Boolean {
        val fm = NSFileManager.defaultManager
        if (!fm.fileExistsAtPath(path)) return false
        val attrs = fm.attributesOfItemAtPath(path, error = null)
        val size = (attrs?.get("NSFileSize") as? Number)?.toLong() ?: 0L
        return size > 16L
    }

    private fun safeId(raw: String): String =
        raw.replace(Regex("[^A-Za-z0-9._-]"), "_").take(48).ifBlank { "item" }

    private fun overviewSnapshotPath(): String = "${cachesSubdir("snapshots")}/reading_overview.json"

    private fun readBytesFromPath(path: String): ByteArray? {
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        val len = data.length.toInt()
        if (len <= 0) return ByteArray(0)
        return ByteArray(len).also { out ->
            out.usePinned { pinned ->
                memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
        }
    }

    private suspend fun invalidateOverviewCache() {
        overviewMutex.withLock {
            cachedOverview = null
            cachedOverviewAtMs = 0L
        }
    }

    private suspend fun ensureOfflineIndexLoaded(): MutableSet<String> = offlineIndexMutex.withLock {
        offlinePaperIds?.let { return@withLock it }
        val set = mutableSetOf<String>()
        val fm = NSFileManager.defaultManager
        val dir = cachesSubdir("offline_papers")
        val entries = fm.contentsOfDirectoryAtPath(dir, error = null)
        if (entries != null) {
            for (raw in entries) {
                val fileName = raw as? String ?: continue
                if (!fileName.endsWith(".pdf")) continue
                if (fileExistsAndNonEmpty("$dir/$fileName")) {
                    set.add(fileName.removeSuffix(".pdf"))
                }
            }
        }
        offlinePaperIds = set
        set
    }

    fun hasCachedSession(): Boolean =
        cookieStorage.hasSavedSessionCookie() && !defaults.stringForKey(KEY_USERNAME).isNullOrBlank()

    override suspend fun getSavedBaseUrl(): String = cachedBaseUrl
    override suspend fun getSavedUsername(): String? = defaults.stringForKey(KEY_USERNAME)?.takeIf { it.isNotBlank() }
    override suspend fun getSavedRole(): String? = defaults.stringForKey(KEY_ROLE)?.takeIf { it.isNotBlank() }
    override suspend fun currentOrigin(): String = client.originOf(cachedBaseUrl)
    override suspend fun currentUsername(): String? = getSavedUsername()

    override suspend fun checkSession(): SessionResponse {
        val res = client.getSession()
        if (res.csrf.isNotEmpty()) {
            cachedCsrf = res.csrf
            defaults.setObject(res.csrf, forKey = KEY_CSRF)
        }
        if (res.authenticated) {
            defaults.setObject(res.username, forKey = KEY_USERNAME)
            defaults.setObject(res.role, forKey = KEY_ROLE)
        }
        return res
    }

    override suspend fun login(serverUrl: String, username: String, password: String): SessionResponse {
        val normalized = client.normalizeBaseUrl(serverUrl)
        cachedBaseUrl = normalized
        defaults.setObject(normalized, forKey = KEY_BASE_URL)
        val pre = runCatching { client.getSession() }.getOrNull()
        if (pre != null && pre.csrf.isNotEmpty()) {
            cachedCsrf = pre.csrf
            defaults.setObject(pre.csrf, forKey = KEY_CSRF)
        }
        val loginRes = client.login(LoginRequest(username.trim(), password))
        if (loginRes.csrf.isNotEmpty()) {
            cachedCsrf = loginRes.csrf
            defaults.setObject(loginRes.csrf, forKey = KEY_CSRF)
        }
        val session = client.getSession()
        if (!session.authenticated) {
            throw IllegalStateException("登录状态验证失败，请检查服务器地址或账号密码。")
        }
        defaults.setObject(session.username, forKey = KEY_USERNAME)
        defaults.setObject(session.role, forKey = KEY_ROLE)
        return session
    }

    override suspend fun logout() {
        runCatching { client.logout() }
        cookieStorage.clearAll()
        cachedCsrf = ""
        invalidateOverviewCache()
        NSFileManager.defaultManager.removeItemAtPath(overviewSnapshotPath(), error = null)
        defaults.removeObjectForKey(KEY_CSRF)
        defaults.removeObjectForKey(KEY_USERNAME)
        defaults.removeObjectForKey(KEY_ROLE)
    }

    override suspend fun getActiveSpeakerSessions(): List<ActiveSpeakerSession> =
        client.getActiveSpeakerSessions().sessions

    override suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse =
        client.getSpeakerNotes(sid)

    override suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse =
        client.getSpeakerStatus(sid)

    override suspend fun getSpeakerSource(key: String): String? =
        defaults.stringForKey("speaker_src_${safeId(key)}")?.takeIf { it.isNotBlank() }

    override suspend fun setSpeakerSource(key: String, sourceId: String) {
        defaults.setObject(sourceId, forKey = "speaker_src_${safeId(key)}")
    }

    override suspend fun getDismissedUnmappedIds(): Set<String> =
        defaults.stringForKey(KEY_DISMISSED_UNMAPPED)
            ?.split("|")
            ?.filter { it.isNotBlank() }
            ?.toSet()
            .orEmpty()

    override suspend fun addDismissedUnmappedId(sourceId: String) {
        val next = getDismissedUnmappedIds() + sourceId
        defaults.setObject(next.joinToString("|"), forKey = KEY_DISMISSED_UNMAPPED)
    }

    override suspend fun getSpeakerReadingMode(key: String, sourceId: String): Boolean =
        defaults.boolForKey("speaker_ind_${safeId(key)}_${safeId(sourceId)}")

    override suspend fun setSpeakerReadingMode(key: String, sourceId: String, independent: Boolean) {
        defaults.setBool(independent, forKey = "speaker_ind_${safeId(key)}_${safeId(sourceId)}")
    }

    override suspend fun setBuiltinFontSp(sp: Float) {
        val clamped = sp.coerceIn(14f, 28f)
        defaults.setDouble(clamped.toDouble(), forKey = KEY_FONT_SP)
        _builtinFontSp.value = clamped
        _appSettings.value = _appSettings.value.copy(builtinFontSp = clamped)
    }

    override suspend fun ensureSpeakerPdfCachedPath(source: SpeakerSource, revision: Int): String {
        val dir = cachesSubdir("speaker_pdf")
        val path = "$dir/${safeId(source.id)}_r$revision.pdf"
        if (fileExistsAndNonEmpty(path)) return path
        val bytes = client.downloadBytes(source.url)
        writeBytesToPath(path, bytes)
        return path
    }

    override suspend fun ensureSpeakerHtmlCachedPath(source: SpeakerSource, revision: Int): String {
        val dir = cachesSubdir("speaker_html")
        val path = "$dir/${safeId(source.id)}_r$revision.html"
        if (fileExistsAndNonEmpty(path)) return path
        val bytes = client.downloadBytes(source.url)
        writeBytesToPath(path, bytes)
        return path
    }

    suspend fun ensurePaperReadablePath(paperId: String, fileUrl: String): String {
        val offlinePath = paperOfflinePath(paperId)
        if (fileExistsAndNonEmpty(offlinePath)) return offlinePath
        val dir = cachesSubdir("online_papers")
        val path = "$dir/${safeId(paperId)}.pdf"
        if (fileExistsAndNonEmpty(path)) return path
        val bytes = client.downloadBytes(fileUrl)
        writeBytesToPath(path, bytes)
        return path
    }

    suspend fun ensureAuthImageCachedPath(rawUrl: String): String {
        val resolved = client.resolveUrl(rawUrl)
        val dir = cachesSubdir("auth_images")
        var hash = 0x811c9dc5u
        for (ch in resolved) {
            hash = (hash xor ch.code.toUInt()) * 0x01000193u
        }
        val path = "$dir/img_${hash.toString(16)}_${resolved.length}.bin"
        if (fileExistsAndNonEmpty(path)) return path
        val bytes = client.downloadBytes(resolved)
        if (bytes.size <= 16) throw IllegalStateException("Empty image response")
        writeBytesToPath(path, bytes)
        return path
    }

    suspend fun snapshotSessionCookies(): List<IosCookieSnapshot> = cookieStorage.snapshotAll()

    private fun paperOfflinePath(paperId: String): String =
        "${cachesSubdir("offline_papers")}/${safeId(paperId)}.pdf"

    override suspend fun getCachedReadingOverview(): ReadingOverviewResponse? {
        overviewMutex.withLock {
            cachedOverview?.let { return it }
        }
        val decoded = withContext(Dispatchers.Default) {
            val bytes = readBytesFromPath(overviewSnapshotPath()) ?: return@withContext null
            if (bytes.isEmpty()) return@withContext null
            runCatching { snapshotJson.decodeFromString<ReadingOverviewResponse>(bytes.decodeToString()) }.getOrNull()
        } ?: return null
        overviewMutex.withLock {
            if (cachedOverview == null) {
                cachedOverview = decoded
            }
        }
        return decoded
    }

    override suspend fun getReadingOverview(): ReadingOverviewResponse {
        val now = currentEpochMillis()
        var owner: CompletableDeferred<ReadingOverviewResponse>? = null
        val waitTarget: CompletableDeferred<ReadingOverviewResponse> = overviewMutex.withLock {
            val fresh = cachedOverview
            if (fresh != null && (now - cachedOverviewAtMs) < 5_000L) {
                return fresh
            }
            val existing = inFlightOverview
            if (existing != null) {
                existing
            } else {
                CompletableDeferred<ReadingOverviewResponse>().also {
                    inFlightOverview = it
                    owner = it
                }
            }
        }
        if (owner == null) {
            return waitTarget.await()
        }
        try {
            val fetched = client.getReadingOverview()
            overviewMutex.withLock {
                cachedOverview = fetched
                cachedOverviewAtMs = currentEpochMillis()
                inFlightOverview = null
            }
            sseScope.launch {
                runCatching {
                    val encoded = snapshotJson.encodeToString(fetched).encodeToByteArray()
                    writeBytesToPath(overviewSnapshotPath(), encoded)
                }
            }
            owner!!.complete(fetched)
            return fetched
        } catch (t: Throwable) {
            overviewMutex.withLock {
                inFlightOverview = null
            }
            owner!!.completeExceptionally(t)
            throw t
        }
    }

    override suspend fun isPaperOffline(paperId: String): Boolean =
        safeId(paperId) in ensureOfflineIndexLoaded()

    override suspend fun cachePaperOfflinePath(paperId: String, fileUrl: String): String {
        val dest = paperOfflinePath(paperId)
        val key = safeId(paperId)
        if (fileExistsAndNonEmpty(dest)) {
            ensureOfflineIndexLoaded()
            offlineIndexMutex.withLock { offlinePaperIds?.add(key) }
            return dest
        }
        val bytes = client.downloadBytes(fileUrl)
        writeBytesToPath(dest, bytes)
        ensureOfflineIndexLoaded()
        offlineIndexMutex.withLock { offlinePaperIds?.add(key) }
        return dest
    }

    override suspend fun removePaperOffline(paperId: String) {
        NSFileManager.defaultManager.removeItemAtPath(paperOfflinePath(paperId), error = null)
        offlineIndexMutex.withLock { offlinePaperIds?.remove(safeId(paperId)) }
    }

    override suspend fun createCategory(name: String): CategoryDto {
        val created = client.createCategory(CreateCategoryRequest(name = name.trim()))
        invalidateOverviewCache()
        return created
    }

    override suspend fun deleteCategory(categoryId: String): DeleteCategoryResponse {
        val res = client.deleteCategory(categoryId)
        invalidateOverviewCache()
        return res
    }

    override suspend fun reorderCategories(ids: List<String>, previous: List<String>): OkResponse {
        val res = client.reorderCategories(ReorderCategoriesRequest(ids = ids, previous = previous))
        invalidateOverviewCache()
        return res
    }

    override suspend fun classifyPaper(paperId: String, categoryId: String?, title: String?): OkResponse {
        val body = buildJsonObject {
            put("ids", JsonArray(listOf(JsonPrimitive(paperId))))
            put("category_id", categoryId?.takeIf { it.isNotBlank() }?.let(::JsonPrimitive) ?: JsonNull)
            if (title != null) {
                put("title", JsonPrimitive(title.trim().take(200)))
            }
        }
        val res = client.classifyLiteratureRaw(body)
        invalidateOverviewCache()
        return res
    }

    override suspend fun deletePaper(paperId: String): OkResponse {
        val res = client.deletePaper(paperId)
        removePaperOffline(paperId)
        invalidateOverviewCache()
        return res
    }

    override suspend fun getAgentCapabilities(): AgentCapabilitiesResponse = client.getAgentCapabilities()
    override suspend fun getAgentConversations(): List<AgentConversationSummary> = client.getAgentConversations().conversations
    override suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse =
        client.deleteAgentConversation(conversationId)
    override suspend fun getAgentTask(taskId: String): AgentTaskDto = client.getAgentTask(taskId)
    override suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse =
        client.getAgentConversation(taskId)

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
    ): AgentTaskDto {
        val body = AgentMessagePayloadBuilder.build(
            instruction = instruction,
            operationId = operationId,
            conversationId = conversationId,
            papers = papers,
            annotations = annotations,
            fileIds = fileIds,
            draftRevision = draftRevision,
            slideId = slideId,
            userAction = userAction,
            visualIntent = visualIntent,
            researchLayout = researchLayout,
            webSearch = webSearch,
            uiContext = uiContext
        )
        return client.sendAgentMessage(body)
    }

    override suspend fun cancelAgentTask(taskId: String): AgentTaskDto = client.cancelAgentTask(taskId)
    override suspend fun retryAgentTask(taskId: String, operationId: String): AgentTaskDto =
        client.retryAgentTask(taskId, AgentRetryRequest(operationId))
    override suspend fun getAgentFiles(): AgentFilesResponse = client.getAgentFiles()

    override suspend fun uploadAgentFilePath(localPath: String, displayFileName: String, mimeType: String?): AgentFileDto {
        val data = NSData.dataWithContentsOfFile(localPath)
            ?: throw IllegalStateException("无法读取所选文件。")
        val len = data.length.toInt()
        if (len > 10 * 1024 * 1024) {
            throw IllegalArgumentException("单个附件大小不能超过 10 MB。")
        }
        val bytes = ByteArray(len).also { out ->
            if (len > 0) {
                out.usePinned { pinned ->
                    memcpy(pinned.addressOf(0), data.bytes, data.length)
                }
            }
        }
        return client.uploadAgentFile(bytes, displayFileName, mimeType)
    }

    suspend fun getMaterials() = client.getMaterials()
    suspend fun getStudioIfAllowed() = runCatching { client.getStudio() }.getOrNull()

    suspend fun createEmptyDraft(): CreateDraftResponse {
        if (cachedCsrf.isBlank()) {
            runCatching { checkSession() }
        }
        return client.createEmptyDraft()
    }

    suspend fun startSpeakerSession(kind: String, targetId: String): StartSpeakerResponse {
        if (cachedCsrf.isBlank()) {
            runCatching { checkSession() }
        }
        return client.startSpeakerSession(StartSpeakerRequest(kind = kind, target = targetId))
    }

    suspend fun buildUploadAuthSnapshot(): IosUploadAuthSnapshot {
        if (cachedCsrf.isBlank()) {
            runCatching { checkSession() }
        }
        val targetUrl = Url(client.resolveUrl("/api/drafts"))
        val matching = cookieStorage.get(targetUrl)
        val cookieHeader = if (matching.isNotEmpty()) {
            matching.joinToString("; ") { "${it.name}=${it.value}" }
        } else {
            cookieStorage.snapshotAll().joinToString("; ") { "${it.name}=${it.value}" }
        }
        return IosUploadAuthSnapshot(
            baseUrl = client.normalizeBaseUrl(cachedBaseUrl),
            origin = client.originOf(cachedBaseUrl),
            csrfToken = cachedCsrf,
            cookieHeader = cookieHeader
        )
    }

    suspend fun downloadCachedFileToDir(subDir: String, cacheKey: String, ext: String, url: String): String {
        val dir = cachesSubdir(subDir)
        val path = "$dir/${safeId(cacheKey)}.$ext"
        if (fileExistsAndNonEmpty(path)) return path
        val bytes = client.downloadBytes(url)
        writeBytesToPath(path, bytes)
        return path
    }

    suspend fun loadDeckSpeakerNotes(
        kind: String,
        targetId: String,
        attachments: List<MaterialAttachmentDto>,
        paperPaths: Set<String>,
        notesPdfUrl: String?
    ): IosDeckNotesBundle {
        fun baseNameOf(path: String): String = path.substringAfterLast('/').trim()
        fun inferDocFormat(name: String, rawFormat: String? = null): String {
            val cleaned = rawFormat?.trim()?.lowercase().orEmpty()
            if (cleaned in setOf("html", "docx", "markdown", "text")) return cleaned
            val lower = name.lowercase()
            return when {
                lower.endsWith(".docx") -> "docx"
                lower.endsWith(".md") -> "markdown"
                lower.endsWith(".txt") -> "text"
                else -> "html"
            }
        }
        fun isExplicitScriptPdf(name: String): Boolean {
            val lower = name.lowercase()
            return lower.contains("讲稿") || lower.contains("备注") || lower.contains("script") || lower.contains("notes")
        }
        val normPaperNames = paperPaths.map { baseNameOf(it).lowercase() }.toSet()

        val pdfNotes = mutableListOf<IosDeckPdfNote>()
        val htmlNotes = mutableListOf<IosDeckHtmlNote>()
        val seenPdf = mutableSetOf<String>()
        val seenHtml = mutableSetOf<String>()

        val started = client.startSpeakerSession(StartSpeakerRequest(kind = kind, target = targetId))
        val slides: List<SpeakerSlide> = try {
            val manage = runCatching { client.getSpeakerManageSources(started.id) }.getOrNull()

            // 1) Attached PDF sources
            manage?.sources.orEmpty()
                .filter { it.format.equals("pdf", ignoreCase = true) || it.name.lowercase().endsWith(".pdf") }
                .forEach { src ->
                    val displayName = baseNameOf(src.name).ifBlank { "${src.id}.pdf" }
                    val local = runCatching {
                        downloadCachedFileToDir(
                            subDir = "deck_notes",
                            cacheKey = "src_${kind}_${targetId}_${src.id}",
                            ext = "pdf",
                            url = "/api/speaker/${started.id}/files/${src.id}"
                        )
                    }.getOrNull()
                    if (local != null && seenPdf.add(displayName.lowercase())) {
                        pdfNotes.add(
                            IosDeckPdfNote(
                                key = "src_${src.id}",
                                name = displayName,
                                pages = src.pages,
                                localPath = local,
                                directUrl = null
                            )
                        )
                    }
                }

            // 2) Bundle PDF files (skipping cited paper PDFs)
            manage?.available.orEmpty()
                .filter { it.lowercase().endsWith(".pdf") }
                .forEach { path ->
                    val displayName = baseNameOf(path)
                    if (!isExplicitScriptPdf(displayName) && displayName.lowercase() in normPaperNames) return@forEach
                    if (!seenPdf.add(displayName.lowercase())) return@forEach
                    val attachedId = runCatching {
                        client.attachBundleSpeakerSource(started.id, AttachBundleSourceRequest(path)).id
                    }.getOrNull().orEmpty()
                    if (attachedId.isNotBlank()) {
                        try {
                            val local = downloadCachedFileToDir(
                                subDir = "deck_notes",
                                cacheKey = "bundle_${kind}_${targetId}_${path.hashCode()}",
                                ext = "pdf",
                                url = "/api/speaker/${started.id}/files/$attachedId"
                            )
                            pdfNotes.add(
                                IosDeckPdfNote(
                                    key = "bundle_${path.hashCode()}",
                                    name = displayName,
                                    pages = null,
                                    localPath = local,
                                    directUrl = null
                                )
                            )
                        } catch (_: Throwable) {
                            seenPdf.remove(displayName.lowercase())
                        } finally {
                            runCatching { client.deleteSpeakerSource(started.id, attachedId) }
                        }
                    } else {
                        seenPdf.remove(displayName.lowercase())
                    }
                }

            // 3) Attached HTML / Word / Markdown / TXT sources
            manage?.sources.orEmpty()
                .filter { it.format.lowercase() in setOf("html", "htm", "docx", "markdown", "text") }
                .forEach { src ->
                    val displayName = baseNameOf(src.name).ifBlank { "${src.id}.html" }
                    val local = runCatching {
                        downloadCachedFileToDir(
                            subDir = "deck_notes",
                            cacheKey = "html_src_${kind}_${targetId}_${src.id}",
                            ext = "html",
                            url = "/api/speaker/${started.id}/files/${src.id}"
                        )
                    }.getOrNull()
                    if (local != null && seenHtml.add(displayName.lowercase())) {
                        htmlNotes.add(
                            IosDeckHtmlNote(
                                key = "html_src_${src.id}",
                                name = displayName,
                                format = inferDocFormat(displayName, src.format),
                                localPath = local
                            )
                        )
                    }
                }

            // 4) Bundle HTML / Word / Markdown / TXT files
            manage?.available.orEmpty()
                .filter { path ->
                    val lower = path.lowercase()
                    lower.endsWith(".html") || lower.endsWith(".htm") ||
                        lower.endsWith(".docx") || lower.endsWith(".md") || lower.endsWith(".txt")
                }
                .forEach { path ->
                    val displayName = baseNameOf(path)
                    if (!seenHtml.add(displayName.lowercase())) return@forEach
                    val attachedId = runCatching {
                        client.attachBundleSpeakerSource(started.id, AttachBundleSourceRequest(path)).id
                    }.getOrNull().orEmpty()
                    if (attachedId.isNotBlank()) {
                        try {
                            val local = downloadCachedFileToDir(
                                subDir = "deck_notes",
                                cacheKey = "html_bundle_${kind}_${targetId}_${path.hashCode()}",
                                ext = "html",
                                url = "/api/speaker/${started.id}/files/$attachedId"
                            )
                            htmlNotes.add(
                                IosDeckHtmlNote(
                                    key = "html_bundle_${path.hashCode()}",
                                    name = displayName,
                                    format = inferDocFormat(displayName),
                                    localPath = local
                                )
                            )
                        } catch (_: Throwable) {
                            seenHtml.remove(displayName.lowercase())
                        } finally {
                            runCatching { client.deleteSpeakerSource(started.id, attachedId) }
                        }
                    } else {
                        seenHtml.remove(displayName.lowercase())
                    }
                }

            if (manage != null) {
                manage.slides
            } else if (!started.legacy && started.total > 0) {
                runCatching { client.getSpeakerNotes(started.id).slides }.getOrDefault(emptyList())
            } else {
                emptyList()
            }
        } finally {
            runCatching { client.endSpeakerSession(started.id) }
        }

        // 5) Direct PDF attachments / standalone notesPdfUrl fallback
        attachments.forEach { att ->
            val url = att.url.ifBlank { att.downloadUrl }
            val name = baseNameOf(att.name).ifBlank { "讲稿.pdf" }
            if (url.isNotBlank() && name.lowercase().endsWith(".pdf") &&
                (isExplicitScriptPdf(name) || name.lowercase() !in normPaperNames) &&
                seenPdf.add(name.lowercase())
            ) {
                pdfNotes.add(
                    IosDeckPdfNote(
                        key = "att_${att.name.hashCode()}",
                        name = name,
                        pages = null,
                        localPath = null,
                        directUrl = url
                    )
                )
            }
        }
        if (!notesPdfUrl.isNullOrBlank() && notesPdfUrl.lowercase().substringBefore('?').endsWith(".pdf")) {
            val urlName = baseNameOf(notesPdfUrl.substringBefore('?')).ifBlank { "讲稿.pdf" }
            if (seenPdf.add(urlName.lowercase())) {
                pdfNotes.add(
                    IosDeckPdfNote(
                        key = "notes_$targetId",
                        name = urlName,
                        pages = null,
                        localPath = null,
                        directUrl = notesPdfUrl
                    )
                )
            }
        }

        return IosDeckNotesBundle(
            slides = slides,
            pdfNotes = pdfNotes,
            htmlNotes = htmlNotes
        )
    }

    override suspend fun deleteAgentFile(fileId: String): AgentDeleteResponse = client.deleteAgentFile(fileId)
    override suspend fun createDraftPreview(draftId: String): DeckPreviewResponse = client.createDraftPreview(draftId)
    override suspend fun applyDraftHistory(
        draftId: String,
        direction: String,
        revision: String,
        operationId: String
    ): JsonObject = client.applyDraftHistory(draftId, direction, DeckHistoryRequest(revision = revision, operationId = operationId))

    override suspend fun exportDeckToPdfPath(isDraft: Boolean, targetId: String): String {
        throw UnsupportedOperationException("iOS 演示文稿导出 PDF 将在 Phase 3.2 接入")
    }

    override suspend fun downloadAgentArtifactPath(url: String, fileName: String, keyHint: String): String {
        val dir = cachesSubdir("agent_artifacts")
        val dest = "$dir/${safeId(keyHint)}_${safeId(fileName)}"
        if (fileExistsAndNonEmpty(dest)) return dest
        val bytes = client.downloadBytes(url)
        writeBytesToPath(dest, bytes)
        return dest
    }

    override fun openAgentEventStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): CancellableStream {
        val job = sseScope.launch {
            try {
                client.streamAgentTask(taskId, after).collect { ev ->
                    onEvent(ev)
                }
                onClosed()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) {
                    return@launch
                }
                onFailure(t)
            }
        }
        return CancellableStream { job.cancel() }
    }

    override fun formatError(t: Throwable): String = client.formatThrowable(t)
    override fun parseApiError(t: Throwable): ParsedApiError = client.parseApiError(t)
    override fun httpStatusCode(t: Throwable): Int? = (t as? ZhixuHttpException)?.statusCode

    fun collectStorageStats(paperTitleMap: Map<String, String>): IosStorageStats {
        val fm = NSFileManager.defaultManager
        val files = mutableListOf<IosCachedFileItem>()
        var offlineBytes = 0L
        var offlineCount = 0
        var speakerBytes = 0L
        var speakerCount = 0
        var otherBytes = 0L
        var otherCount = 0

        val dirSpecs = listOf(
            Triple("offline_papers", "offline", "离线论文"),
            Triple("speaker_pdf", "speaker", "讲稿 PDF 缓存"),
            Triple("speaker_html", "speaker", "讲稿文档缓存"),
            Triple("deck_notes", "speaker", "演示讲稿缓存"),
            Triple("online_papers", "other", "在线阅读缓存"),
            Triple("auth_images", "other", "封面缩略图"),
            Triple("agent_artifacts", "other", "AI 产物附件")
        )

        for ((subdir, group, categoryLabel) in dirSpecs) {
            val dir = cachesSubdir(subdir)
            val entries = fm.contentsOfDirectoryAtPath(dir, error = null) ?: continue
            for (rawEntry in entries) {
                val fileName = rawEntry as? String ?: continue
                if (fileName.startsWith(".")) continue
                val fullPath = "$dir/$fileName"
                val attrs = fm.attributesOfItemAtPath(fullPath, error = null)
                val size = (attrs?.get("NSFileSize") as? Number)?.toLong() ?: 0L
                val friendlyName = if (subdir == "offline_papers" || subdir == "online_papers") {
                    val stem = fileName.substringBeforeLast('.')
                    paperTitleMap[stem]?.let { "$it.pdf" } ?: fileName
                } else {
                    fileName
                }
                files.add(
                    IosCachedFileItem(
                        path = fullPath,
                        name = friendlyName,
                        group = group,
                        categoryLabel = categoryLabel,
                        sizeBytes = size
                    )
                )
                when (group) {
                    "offline" -> { offlineBytes += size; offlineCount++ }
                    "speaker" -> { speakerBytes += size; speakerCount++ }
                    else -> { otherBytes += size; otherCount++ }
                }
            }
        }

        val sorted = files.sortedByDescending { it.sizeBytes }
        return IosStorageStats(
            totalBytes = offlineBytes + speakerBytes + otherBytes,
            offlineBytes = offlineBytes,
            offlineCount = offlineCount,
            speakerBytes = speakerBytes,
            speakerCount = speakerCount,
            otherBytes = otherBytes,
            otherCount = otherCount,
            files = sorted
        )
    }

    fun deleteCachedPaths(paths: List<String>) {
        val fm = NSFileManager.defaultManager
        val offlineDir = cachesSubdir("offline_papers")
        var invalidatedOffline = false
        for (p in paths) {
            if (p.startsWith(offlineDir)) invalidatedOffline = true
            fm.removeItemAtPath(p, error = null)
        }
        if (invalidatedOffline) {
            sseScope.launch {
                offlineIndexMutex.withLock { offlinePaperIds = null }
            }
        }
    }

    fun clearCacheGroup(group: String) {
        val fm = NSFileManager.defaultManager
        val subdirs = when (group) {
            "offline" -> listOf("offline_papers")
            "speaker" -> listOf("speaker_pdf", "speaker_html", "deck_notes")
            "other" -> listOf("online_papers", "auth_images", "agent_artifacts")
            else -> listOf(
                "offline_papers",
                "speaker_pdf",
                "speaker_html",
                "deck_notes",
                "online_papers",
                "auth_images",
                "agent_artifacts"
            )
        }
        for (subdir in subdirs) {
            val dir = cachesSubdir(subdir)
            val entries = fm.contentsOfDirectoryAtPath(dir, error = null) ?: continue
            for (rawEntry in entries) {
                val name = rawEntry as? String ?: continue
                fm.removeItemAtPath("$dir/$name", error = null)
            }
        }
        if ("offline_papers" in subdirs) {
            sseScope.launch {
                offlineIndexMutex.withLock { offlinePaperIds = mutableSetOf() }
            }
        }
    }

    companion object {
        private const val KEY_BASE_URL = "zhixu_ios_base_url"
        private const val KEY_CSRF = "zhixu_ios_csrf"
        private const val KEY_USERNAME = "zhixu_ios_username"
        private const val KEY_ROLE = "zhixu_ios_role"
        private const val KEY_DARK_THEME = "zhixu_ios_dark_theme"
        private const val KEY_THEME_MODE = "zhixu_ios_theme_mode"
        private const val KEY_PDF_PAGING = "zhixu_ios_pdf_paging"
        private const val KEY_PDF_FILTER = "zhixu_ios_pdf_filter"
        private const val KEY_HIGHLIGHT_COLOR = "zhixu_ios_highlight_color"
        private const val KEY_KEEP_SCREEN_ON = "zhixu_ios_keep_screen_on"
        private const val KEY_SPEAKER_AUTO_COLLAPSE = "zhixu_ios_speaker_auto_collapse"
        private const val KEY_NOTIFY_AGENT = "zhixu_ios_notify_agent"
        private const val KEY_NOTIFY_SPEAKER = "zhixu_ios_notify_speaker"
        private const val KEY_FONT_SP = "zhixu_ios_font_sp"
        private const val KEY_DISMISSED_UNMAPPED = "zhixu_ios_dismissed_unmapped"
    }
}
