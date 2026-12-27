package site.sangyong.zhixu.data.repository

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.sse.EventSource
import retrofit2.HttpException
import site.sangyong.zhixu.data.prefs.AppSettings
import site.sangyong.zhixu.core.update.UpdateCheckLogic
import site.sangyong.zhixu.data.cache.CacheStorageStats
import site.sangyong.zhixu.data.cache.CachedFileItem
import site.sangyong.zhixu.data.cache.OfflineCacheManager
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
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import site.sangyong.zhixu.data.model.AttachBundleSourceRequest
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
import site.sangyong.zhixu.data.model.MaterialAttachmentDto
import site.sangyong.zhixu.data.model.MaterialDto
import site.sangyong.zhixu.data.model.MaterialVisibilityRequest
import site.sangyong.zhixu.data.model.OkResponse
import site.sangyong.zhixu.data.model.PaperAnnotationDto
import site.sangyong.zhixu.data.model.PaperDto
import site.sangyong.zhixu.data.model.PdfExportResponse
import site.sangyong.zhixu.data.model.PushDeviceRegisterRequest
import site.sangyong.zhixu.data.model.ReadingOverviewResponse
import site.sangyong.zhixu.data.model.ReadingStateDto
import site.sangyong.zhixu.data.model.ReorderCategoriesRequest
import site.sangyong.zhixu.data.model.SaveAnnotationRequest
import site.sangyong.zhixu.data.model.SaveReadingRequest
import site.sangyong.zhixu.data.model.SessionResponse
import site.sangyong.zhixu.data.model.SpeakerNotesResponse
import site.sangyong.zhixu.data.model.SpeakerSlide
import site.sangyong.zhixu.data.model.SpeakerSource
import site.sangyong.zhixu.data.model.SpeakerStatusResponse
import site.sangyong.zhixu.data.model.StartSpeakerRequest
import site.sangyong.zhixu.data.model.StartSpeakerResponse
import site.sangyong.zhixu.data.model.StudioResponse
import site.sangyong.zhixu.data.model.UploadPaperResponse
import site.sangyong.zhixu.data.model.WithdrawMaterialRequest
import site.sangyong.zhixu.data.network.ZhixuNetworkClient
import site.sangyong.zhixu.data.prefs.AppPreferences
import java.io.File
import java.security.MessageDigest

data class DeckPdfNoteItem(
    val key: String,
    val name: String,
    val pages: Int? = null,
    val localFile: File? = null,
    val directUrl: String? = null,
    val isWhitelisted: Boolean = false
)

data class DeckHtmlNoteItem(
    val key: String,
    val name: String,
    val format: String,
    val localFile: File
)

data class DeckSpeakerNotesBundle(
    val slides: List<SpeakerSlide> = emptyList(),
    val pdfNotes: List<DeckPdfNoteItem> = emptyList(),
    val htmlNotes: List<DeckHtmlNoteItem> = emptyList(),
    val filteredOutPaperCount: Int = 0
)

class ZhixuRepository(
    val network: ZhixuNetworkClient,
    val prefs: AppPreferences,
    val cacheManager: OfflineCacheManager,
    private val tempDir: File
) : ZhixuGateway {
    private val api get() = network.api

    override val appSettingsFlow: Flow<AppSettings> get() = prefs.appSettingsFlow
    override val builtinFontSpFlow: Flow<Float> get() = prefs.builtinFontSpFlow

    override suspend fun getSavedBaseUrl(): String = prefs.getBaseUrl()
    override suspend fun getSavedUsername(): String? = prefs.getUsername()
    override suspend fun getSavedRole(): String? = prefs.getRole()
    override suspend fun getSpeakerSource(key: String): String? = prefs.getSpeakerSource(key)
    override suspend fun setSpeakerSource(key: String, sourceId: String) = prefs.setSpeakerSource(key, sourceId)
    override suspend fun getDismissedUnmappedIds(): Set<String> = prefs.getDismissedUnmappedIds()
    override suspend fun addDismissedUnmappedId(sourceId: String) = prefs.addDismissedUnmappedId(sourceId)
    override suspend fun getSpeakerReadingMode(key: String, sourceId: String): Boolean = prefs.getSpeakerReadingMode(key, sourceId)
    override suspend fun setSpeakerReadingMode(key: String, sourceId: String, independent: Boolean) = prefs.setSpeakerReadingMode(key, sourceId, independent)
    override suspend fun setBuiltinFontSp(sp: Float) = prefs.setBuiltinFontSp(sp)
    override suspend fun ensureSpeakerPdfCachedPath(source: SpeakerSource, revision: Int): String =
        ensureSpeakerPdfCached(source, revision).absolutePath
    override suspend fun ensureSpeakerHtmlCachedPath(source: SpeakerSource, revision: Int): String =
        ensureSpeakerHtmlCached(source, revision).absolutePath
    override suspend fun cachePaperOfflinePath(paperId: String, fileUrl: String): String =
        cachePaperOffline(paperId, fileUrl).absolutePath
    override suspend fun uploadAgentFilePath(localPath: String, displayFileName: String, mimeType: String?): AgentFileDto =
        uploadAgentFile(File(localPath), displayFileName, mimeType)
    override suspend fun exportDeckToPdfPath(isDraft: Boolean, targetId: String): String =
        exportDeckToPdf(isDraft = isDraft, targetId = targetId).absolutePath
    override suspend fun downloadAgentArtifactPath(url: String, fileName: String, keyHint: String): String =
        downloadAgentArtifact(url, fileName, keyHint).absolutePath
    override fun openAgentEventStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): CancellableStream {
        val es = openAgentStream(taskId, after, onEvent, onFailure, onClosed)
        return CancellableStream { es.cancel() }
    }
    override fun formatError(t: Throwable): String = network.formatThrowable(t)
    override fun parseApiError(t: Throwable): ParsedApiError {
        val parsed = network.parseApiError(t)
        return ParsedApiError(
            httpStatus = parsed.httpStatus,
            code = parsed.code,
            message = parsed.message
        )
    }
    override fun httpStatusCode(t: Throwable): Int? = (t as? HttpException)?.code()

    @Volatile
    private var cachedLibraryPaperIds: Set<String>? = null

    @Volatile
    private var cachedLibraryIdsAtMs: Long = 0L

    @Volatile
    private var cachedUsername: String? = network.authStore.getUsername()

    private class TtlCacheEntry<T>(val value: T, val savedAtMs: Long)

    private val listCacheTtlMs = 5_000L
    private val snapshotDir: File by lazy { File(tempDir, "api_snapshots").apply { mkdirs() } }

    private val readingMutex = Mutex()
    @Volatile private var readingCache: TtlCacheEntry<ReadingOverviewResponse>? = null
    private var readingInFlight: CompletableDeferred<ReadingOverviewResponse>? = null

    private val materialsMutex = Mutex()
    @Volatile private var materialsCache: TtlCacheEntry<List<MaterialDto>>? = null
    private var materialsInFlight: CompletableDeferred<List<MaterialDto>>? = null

    private val studioMutex = Mutex()
    @Volatile private var studioCache: TtlCacheEntry<StudioResponse?>? = null
    private var studioInFlight: CompletableDeferred<StudioResponse?>? = null

    private fun accountScopeKey(): String {
        val raw = "${AppPreferences.originOf(network.authStore.getBaseUrl())}:${cachedUsername.orEmpty().lowercase()}"
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").take(80)
    }

    private fun snapshotFile(name: String): File =
        File(snapshotDir, "${accountScopeKey()}_$name.json")

    private inline fun <reified T> readSnapshot(name: String): T? = runCatching {
        val file = snapshotFile(name)
        if (!file.isFile || file.length() <= 0L) return null
        network.json.decodeFromString<T>(file.readText())
    }.getOrNull()

    private inline fun <reified T> writeSnapshot(name: String, value: T) {
        runCatching {
            val file = snapshotFile(name)
            file.parentFile?.mkdirs()
            val encoded = network.json.encodeToString(value)
            val part = File(file.parentFile, "${file.name}.part")
            part.writeText(encoded)
            if (file.exists()) file.delete()
            if (!part.renameTo(file)) {
                part.copyTo(file, overwrite = true)
                part.delete()
            }
        }
    }

    fun invalidateListCaches(clearDisk: Boolean = false) {
        readingCache = null
        materialsCache = null
        studioCache = null
        cachedLibraryPaperIds = null
        cachedLibraryIdsAtMs = 0L
        if (clearDisk) {
            runCatching { snapshotDir.deleteRecursively() }
        }
    }

    override suspend fun getCachedReadingOverview(): ReadingOverviewResponse? {
        readingCache?.value?.let { return it }
        return withContext(Dispatchers.IO) {
            readSnapshot<ReadingOverviewResponse>("reading")?.also {
                if (readingCache == null) {
                    readingCache = TtlCacheEntry(it, 0L)
                }
            }
        }
    }

    suspend fun getCachedMaterials(): List<MaterialDto>? {
        materialsCache?.value?.let { return it }
        return withContext(Dispatchers.IO) {
            readSnapshot<List<MaterialDto>>("materials")?.also {
                if (materialsCache == null) {
                    materialsCache = TtlCacheEntry(it, 0L)
                }
            }
        }
    }

    suspend fun getCachedStudio(): StudioResponse? {
        studioCache?.value?.let { return it }
        return withContext(Dispatchers.IO) {
            readSnapshot<StudioResponse>("studio")?.also {
                if (studioCache == null) {
                    studioCache = TtlCacheEntry(it, 0L)
                }
            }
        }
    }

    private suspend fun getLibraryPaperIdsCached(): Set<String> {
        val now = System.currentTimeMillis()
        val cached = cachedLibraryPaperIds
        if (cached != null && (now - cachedLibraryIdsAtMs) < 60_000L) {
            return cached
        }
        val ids = api.getLiterature().papers.map { it.id.lowercase() }.toSet()
        cachedLibraryPaperIds = ids
        cachedLibraryIdsAtMs = now
        return ids
    }

    override suspend fun currentOrigin(): String = AppPreferences.originOf(network.authStore.getBaseUrl())
    override suspend fun currentUsername(): String? =
        cachedUsername ?: prefs.getUsername()?.also {
            cachedUsername = it
            network.authStore.setUsernameSync(it)
        }

    override suspend fun checkSession(): SessionResponse {
        val res = api.getSession()
        if (res.csrf.isNotEmpty()) {
            network.authStore.setCsrfTokenSync(res.csrf)
        }
        if (res.authenticated) {
            cachedUsername = res.username
            network.authStore.setUsernameSync(res.username)
            prefs.saveSessionUser(res.username, res.role, res.permissions, res.csrf)
        }
        return res
    }

    override suspend fun login(serverUrl: String, username: String, password: String): SessionResponse {
        invalidateListCaches(clearDisk = true)
        network.authStore.setBaseUrlSync(serverUrl)
        val pre = api.getSession()
        if (pre.csrf.isNotEmpty()) {
            network.authStore.setCsrfTokenSync(pre.csrf)
        }
        val loginRes = api.login(LoginRequest(username.trim(), password))
        if (loginRes.csrf.isNotEmpty()) {
            network.authStore.setCsrfTokenSync(loginRes.csrf)
        }
        val session = api.getSession()
        if (!session.authenticated) {
            throw IllegalStateException("登录状态验证失败，请检查服务器 Cookie 或 Origin 配置。")
        }
        cachedUsername = session.username
        network.authStore.setUsernameSync(session.username)
        prefs.saveSessionUser(session.username, session.role, session.permissions, session.csrf)
        return session
    }

    suspend fun registerPushDevice(request: PushDeviceRegisterRequest) {
        api.registerPushDevice(request)
    }

    suspend fun unregisterPushDevice(deviceId: String) {
        api.unregisterPushDevice(deviceId)
    }

    override suspend fun logout() {
        runCatching {
            val did = prefs.getExistingPushDeviceId()
            if (!did.isNullOrBlank()) api.unregisterPushDevice(did)
        }
        runCatching { api.logout() }
        invalidateListCaches(clearDisk = true)
        cachedUsername = null
        network.cookieJar.clearAll()
        prefs.clearAuth()
    }

    override suspend fun getActiveSpeakerSessions(): List<ActiveSpeakerSession> =
        api.getActiveSpeakerSessions().sessions

    override suspend fun getSpeakerNotes(sid: String): SpeakerNotesResponse =
        api.getSpeakerNotes(sid)

    override suspend fun getSpeakerStatus(sid: String): SpeakerStatusResponse =
        api.getSpeakerStatus(sid)

    suspend fun ensureSpeakerPdfCached(source: SpeakerSource, revision: Int): File {
        val origin = currentOrigin()
        val user = currentUsername()
        val dest = cacheManager.speakerPdfFile(origin, user, source.id, revision)
        if (dest.isFile && dest.length() > 16) return dest
        return try {
            network.downloadToFile(source.url, dest)
        } catch (t: Throwable) {
            cacheManager.latestCachedSpeakerPdf(origin, user, source.id) ?: throw t
        }
    }

    suspend fun ensureSpeakerHtmlCached(source: SpeakerSource, revision: Int): File {
        val origin = currentOrigin()
        val user = currentUsername()
        val dest = cacheManager.speakerHtmlFile(origin, user, source.id, revision)
        if (dest.isFile && dest.length() > 16) return dest
        return try {
            network.downloadToFile(source.url, dest)
        } catch (t: Throwable) {
            cacheManager.latestCachedSpeakerHtml(origin, user, source.id) ?: throw t
        }
    }

    override suspend fun getReadingOverview(): ReadingOverviewResponse {
        val now = System.currentTimeMillis()
        readingCache?.takeIf { it.savedAtMs > 0L && (now - it.savedAtMs) < listCacheTtlMs }?.let { return it.value }
        val (deferred, isOwner) = readingMutex.withLock {
            readingCache?.takeIf { it.savedAtMs > 0L && (System.currentTimeMillis() - it.savedAtMs) < listCacheTtlMs }?.let {
                return it.value
            }
            val existing = readingInFlight
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<ReadingOverviewResponse>()
                readingInFlight = created
                created to true
            }
        }
        if (!isOwner) return deferred.await()
        return try {
            val fresh = api.getReadingOverview()
            readingCache = TtlCacheEntry(fresh, System.currentTimeMillis())
            withContext(Dispatchers.IO) { writeSnapshot("reading", fresh) }
            deferred.complete(fresh)
            fresh
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            readingMutex.withLock {
                if (readingInFlight === deferred) readingInFlight = null
            }
        }
    }

    suspend fun getLiterature(): LiteratureResponse = api.getLiterature()

    override suspend fun createCategory(name: String): CategoryDto =
        api.createCategory(CreateCategoryRequest(name = name.trim())).also { invalidateListCaches() }

    override suspend fun deleteCategory(categoryId: String): DeleteCategoryResponse =
        api.deleteCategory(categoryId).also { invalidateListCaches() }

    override suspend fun reorderCategories(ids: List<String>, previous: List<String>): OkResponse =
        api.reorderCategories(ReorderCategoriesRequest(ids = ids, previous = previous)).also { invalidateListCaches() }

    override suspend fun classifyPaper(paperId: String, categoryId: String?, title: String?): OkResponse {
        val body = buildJsonObject {
            put("ids", JsonArray(listOf(JsonPrimitive(paperId))))
            put("category_id", categoryId?.takeIf { it.isNotBlank() }?.let(::JsonPrimitive) ?: JsonNull)
            if (title != null) {
                put("title", JsonPrimitive(title.trim().take(200)))
            }
        }
        return api.classifyLiteratureRaw(body).also { invalidateListCaches() }
    }

    override suspend fun deletePaper(paperId: String): OkResponse {
        val res = api.deletePaper(paperId)
        cacheManager.deletePaperCache(currentOrigin(), currentUsername(), paperId)
        invalidateListCaches()
        return res
    }

    suspend fun getPaperFile(paperId: String, fileUrl: String): Pair<File, Boolean> {
        val origin = currentOrigin()
        val user = currentUsername()
        val offlineFile = cacheManager.paperFile(origin, user, paperId)
        if (offlineFile.isFile && offlineFile.length() > 16) {
            return offlineFile to true
        }
        val onlineDir = File(tempDir, "online_papers").apply { mkdirs() }
        val tmpFile = File(onlineDir, "${paperId.take(32)}.pdf")
        if (tmpFile.isFile && tmpFile.length() > 16) {
            return tmpFile to false
        }
        network.downloadToFile(fileUrl, tmpFile)
        return tmpFile to false
    }

    override suspend fun isPaperOffline(paperId: String): Boolean = withContext(Dispatchers.IO) {
        cacheManager.isPaperCached(currentOrigin(), currentUsername(), paperId)
    }

    suspend fun cachePaperOffline(paperId: String, fileUrl: String): File {
        val origin = currentOrigin()
        val user = currentUsername()
        val dest = cacheManager.paperFile(origin, user, paperId)
        if (dest.isFile && dest.length() > 16) {
            cacheManager.markPaperCached(origin, user, paperId)
            return dest
        }
        val onlineTmp = File(File(tempDir, "online_papers"), "${paperId.take(32)}.pdf")
        if (onlineTmp.isFile && onlineTmp.length() > 16) {
            withContext(Dispatchers.IO) { onlineTmp.copyTo(dest, overwrite = true) }
            cacheManager.markPaperCached(origin, user, paperId)
            return dest
        }
        return network.downloadToFile(fileUrl, dest).also {
            cacheManager.markPaperCached(origin, user, paperId)
        }
    }

    override suspend fun removePaperOffline(paperId: String) {
        cacheManager.deletePaperCache(currentOrigin(), currentUsername(), paperId)
    }

    suspend fun getReadingState(paperId: String): ReadingStateDto = api.getReadingState(paperId)

    suspend fun saveReadingState(paperId: String, request: SaveReadingRequest): ReadingStateDto =
        api.saveReadingState(paperId, request).also { invalidateListCaches() }

    suspend fun getPaperAnnotations(paperId: String, materialId: String = "library"): List<PaperAnnotationDto> =
        api.getPaperAnnotations(mid = materialId, pid = paperId)

    suspend fun addPaperAnnotation(
        paperId: String,
        request: SaveAnnotationRequest,
        materialId: String = "library"
    ): PaperAnnotationDto = api.addPaperAnnotation(mid = materialId, pid = paperId, request = request).also { invalidateListCaches() }

    suspend fun updatePaperAnnotation(
        paperId: String,
        annotationId: String,
        request: SaveAnnotationRequest,
        materialId: String = "library"
    ): PaperAnnotationDto = api.updatePaperAnnotation(mid = materialId, pid = paperId, aid = annotationId, request = request).also { invalidateListCaches() }

    suspend fun deletePaperAnnotation(
        paperId: String,
        annotationId: String,
        materialId: String = "library"
    ) {
        api.deletePaperAnnotation(mid = materialId, pid = paperId, aid = annotationId)
        invalidateListCaches()
    }

    suspend fun uploadSharedPdf(
        localPdfFile: File,
        displayFileName: String,
        customTitle: String,
        categoryId: String?,
        cacheOffline: Boolean
    ): UploadPaperResponse {
        val res = network.uploadPdfFile(localPdfFile, displayFileName, categoryId)
        val trimmed = customTitle.trim()
        if (!res.duplicate && trimmed.isNotEmpty() && trimmed != res.title) {
            runCatching {
                api.classifyLiterature(
                    ClassifyRequest(
                        ids = listOf(res.id),
                        categoryId = categoryId?.takeIf { it.isNotBlank() },
                        title = trimmed.take(200)
                    )
                )
            }
        }
        if (cacheOffline) {
            val origin = currentOrigin()
            val user = currentUsername()
            val dest = cacheManager.paperFile(origin, user, res.id)
            withContext(Dispatchers.IO) {
                localPdfFile.copyTo(dest, overwrite = true)
            }
            cacheManager.markPaperCached(origin, user, res.id)
        }
        invalidateListCaches()
        return res
    }

    suspend fun getMaterials(): List<MaterialDto> {
        val now = System.currentTimeMillis()
        materialsCache?.takeIf { it.savedAtMs > 0L && (now - it.savedAtMs) < listCacheTtlMs }?.let { return it.value }
        val (deferred, isOwner) = materialsMutex.withLock {
            materialsCache?.takeIf { it.savedAtMs > 0L && (System.currentTimeMillis() - it.savedAtMs) < listCacheTtlMs }?.let {
                return it.value
            }
            val existing = materialsInFlight
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<List<MaterialDto>>()
                materialsInFlight = created
                created to true
            }
        }
        if (!isOwner) return deferred.await()
        return try {
            val fresh = api.getMaterials()
            materialsCache = TtlCacheEntry(fresh, System.currentTimeMillis())
            withContext(Dispatchers.IO) { writeSnapshot("materials", fresh) }
            deferred.complete(fresh)
            fresh
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            materialsMutex.withLock {
                if (materialsInFlight === deferred) materialsInFlight = null
            }
        }
    }

    suspend fun getStudioIfAllowed(): StudioResponse? {
        val now = System.currentTimeMillis()
        studioCache?.takeIf { it.savedAtMs > 0L && (now - it.savedAtMs) < listCacheTtlMs }?.let { return it.value }
        val (deferred, isOwner) = studioMutex.withLock {
            studioCache?.takeIf { it.savedAtMs > 0L && (System.currentTimeMillis() - it.savedAtMs) < listCacheTtlMs }?.let {
                return it.value
            }
            val existing = studioInFlight
            if (existing != null) {
                existing to false
            } else {
                val created = CompletableDeferred<StudioResponse?>()
                studioInFlight = created
                created to true
            }
        }
        if (!isOwner) return deferred.await()
        return try {
            val fresh = runCatching { api.getStudio() }.getOrNull()
            studioCache = TtlCacheEntry(fresh, System.currentTimeMillis())
            if (fresh != null) {
                withContext(Dispatchers.IO) { writeSnapshot("studio", fresh) }
            }
            deferred.complete(fresh)
            fresh
        } catch (t: Throwable) {
            deferred.completeExceptionally(t)
            throw t
        } finally {
            studioMutex.withLock {
                if (studioInFlight === deferred) studioInFlight = null
            }
        }
    }

    suspend fun loadDeckSpeakerNotes(
        kind: String,
        targetId: String,
        materialAttachments: List<MaterialAttachmentDto> = emptyList(),
        materialPaperPaths: Set<String> = emptySet(),
        materialPaperIds: Set<String> = emptySet(),
        notesPdfUrl: String? = null
    ): DeckSpeakerNotesBundle {
        val origin = currentOrigin()
        val user = currentUsername()
        val candidates = mutableListOf<DeckPdfNoteItem>()
        val htmlCandidates = mutableListOf<DeckHtmlNoteItem>()
        val seenNames = mutableSetOf<String>()
        val seenHtmlNames = mutableSetOf<String>()
        var filteredCount = 0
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

        val filteredAtts = filterPdfAttachments(
            attachments = materialAttachments,
            materialPaperPaths = materialPaperPaths,
            notesUrl = notesPdfUrl
        )
        filteredCount += (materialAttachments.count { isPdfAttachment(it.name, it.url.ifBlank { it.downloadUrl }) } - filteredAtts.size).coerceAtLeast(0)
        val attByBase = filteredAtts.associateBy { baseNameOf(it.name).lowercase() }

        val started = api.startSpeakerSession(StartSpeakerRequest(kind = kind, target = targetId))
        val slides: List<SpeakerSlide> = try {
            val manage = runCatching { api.getSpeakerManageSources(started.id) }.getOrNull()

            // Layer 1 (Whitelist): Attached speaker PDF sources are explicitly chosen scripts
            manage?.sources.orEmpty()
                .filter { it.format.equals("pdf", ignoreCase = true) || it.name.lowercase().endsWith(".pdf") }
                .forEach { src ->
                    val displayName = baseNameOf(src.name).ifBlank { "${src.id}.pdf" }
                    val local = runCatching {
                        val dest = cacheManager.exportPreviewPdfFile(
                            origin, user, "speaker_note_${kind}_${targetId}_${src.id}"
                        )
                        network.downloadToFile("/api/speaker/${started.id}/files/${src.id}", dest)
                    }.getOrNull()
                    if (local != null && seenNames.add(displayName.lowercase())) {
                        candidates.add(
                            DeckPdfNoteItem(
                                key = "src_${src.id}",
                                name = displayName,
                                pages = src.pages,
                                localFile = local,
                                isWhitelisted = true
                            )
                        )
                    }
                }

            // Layer 2 (Zero-network path exclusion) + gather bundle PDF candidates
            manage?.available.orEmpty()
                .filter { it.lowercase().endsWith(".pdf") }
                .forEach { path ->
                    val displayName = baseNameOf(path)
                    val explicitScript = isExplicitScriptPdfName(displayName)
                    if (!explicitScript && isTaggedPaperPath(path, materialPaperPaths, notesPdfUrl)) {
                        filteredCount++
                        return@forEach
                    }
                    if (!seenNames.add(displayName.lowercase())) return@forEach
                    val directAtt = attByBase[displayName.lowercase()]
                    val directUrl = directAtt?.let { it.url.ifBlank { it.downloadUrl } }?.takeIf { it.isNotBlank() }
                    if (directUrl != null) {
                        candidates.add(
                            DeckPdfNoteItem(
                                key = "att_${path.hashCode()}",
                                name = displayName,
                                directUrl = directUrl,
                                isWhitelisted = explicitScript
                            )
                        )
                    } else {
                        val attachedId = runCatching {
                            api.attachBundleSpeakerSource(started.id, AttachBundleSourceRequest(path)).id
                        }.getOrNull().orEmpty()
                        if (attachedId.isNotBlank()) {
                            try {
                                val dest = cacheManager.exportPreviewPdfFile(
                                    origin, user, "speaker_bundle_${kind}_${targetId}_${path.hashCode()}"
                                )
                                val downloaded = network.downloadToFile("/api/speaker/${started.id}/files/$attachedId", dest)
                                candidates.add(
                                    DeckPdfNoteItem(
                                        key = "bundle_${path.hashCode()}",
                                        name = displayName,
                                        localFile = downloaded,
                                        isWhitelisted = explicitScript
                                    )
                                )
                            } catch (_: Throwable) {
                                seenNames.remove(displayName.lowercase())
                            } finally {
                                runCatching { api.deleteSpeakerSource(started.id, attachedId) }
                            }
                        } else {
                            seenNames.remove(displayName.lowercase())
                        }
                    }
                }

            // Layer 1 (Whitelist): Attached HTML/document speaker sources (served safely as HTML by backend)
            manage?.sources.orEmpty()
                .filter { it.format.lowercase() in setOf("html", "htm", "docx", "markdown", "text") }
                .forEach { src ->
                    val displayName = baseNameOf(src.name).ifBlank { "${src.id}.html" }
                    val local = runCatching {
                        val dest = cacheManager.exportPreviewHtmlFile(
                            origin, user, "speaker_html_src_${kind}_${targetId}_${src.id}"
                        )
                        network.downloadToFile("/api/speaker/${started.id}/files/${src.id}", dest)
                    }.getOrNull()
                    if (local != null && seenHtmlNames.add(displayName.lowercase())) {
                        htmlCandidates.add(
                            DeckHtmlNoteItem(
                                key = "html_src_${src.id}",
                                name = displayName,
                                format = inferDocFormat(displayName, src.format),
                                localFile = local
                            )
                        )
                    }
                }

            // Bundle HTML / Word / Markdown / TXT speaker files
            manage?.available.orEmpty()
                .filter { path ->
                    val lower = path.lowercase()
                    lower.endsWith(".html") || lower.endsWith(".htm") ||
                        lower.endsWith(".docx") || lower.endsWith(".md") || lower.endsWith(".txt")
                }
                .forEach { path ->
                    val displayName = baseNameOf(path)
                    if (!seenHtmlNames.add(displayName.lowercase())) return@forEach
                    val attachedId = runCatching {
                        api.attachBundleSpeakerSource(started.id, AttachBundleSourceRequest(path)).id
                    }.getOrNull().orEmpty()
                    if (attachedId.isNotBlank()) {
                        try {
                            val dest = cacheManager.exportPreviewHtmlFile(
                                origin, user, "speaker_html_bundle_${kind}_${targetId}_${path.hashCode()}"
                            )
                            val downloaded = network.downloadToFile("/api/speaker/${started.id}/files/$attachedId", dest)
                            htmlCandidates.add(
                                DeckHtmlNoteItem(
                                    key = "html_bundle_${path.hashCode()}",
                                    name = displayName,
                                    format = inferDocFormat(displayName),
                                    localFile = downloaded
                                )
                            )
                        } catch (_: Throwable) {
                            seenHtmlNames.remove(displayName.lowercase())
                        } finally {
                            runCatching { api.deleteSpeakerSource(started.id, attachedId) }
                        }
                    } else {
                        seenHtmlNames.remove(displayName.lowercase())
                    }
                }

            if (manage != null) {
                manage.slides
            } else if (!started.legacy && started.total > 0) {
                api.getSpeakerNotes(started.id).slides
            } else {
                emptyList()
            }
        } finally {
            runCatching { api.endSpeakerSession(started.id) }
        }

        // Remaining PDF attachments from published material metadata
        filteredAtts.forEach { att ->
            val displayName = baseNameOf(att.name).ifBlank { "讲稿.pdf" }
            val url = att.url.ifBlank { att.downloadUrl }
            if (url.isNotBlank() && seenNames.add(displayName.lowercase())) {
                candidates.add(
                    DeckPdfNoteItem(
                        key = "mat_${att.name.hashCode()}",
                        name = displayName,
                        directUrl = url,
                        isWhitelisted = isExplicitScriptPdfName(displayName)
                    )
                )
            }
        }

        // Layer 1 (Whitelist): Explicit meta.notes URL
        if (!notesPdfUrl.isNullOrBlank() && notesPdfUrl.lowercase().substringBefore('?').endsWith(".pdf")) {
            val urlName = baseNameOf(notesPdfUrl.substringBefore('?')).ifBlank { "讲稿.pdf" }
            val existingIdx = candidates.indexOfFirst { it.name.equals(urlName, ignoreCase = true) }
            if (existingIdx >= 0) {
                candidates[existingIdx] = candidates[existingIdx].copy(isWhitelisted = true)
            } else if (seenNames.add(urlName.lowercase())) {
                candidates.add(
                    DeckPdfNoteItem(
                        key = "notes_${targetId}",
                        name = urlName,
                        directUrl = notesPdfUrl,
                        isWhitelisted = true
                    )
                )
            }
        }

        // Layer 3: Local SHA-256 fingerprint check ONLY for ambiguous (non-whitelisted) candidates
        val ambiguousExist = candidates.any { !it.isWhitelisted }
        val verifiedPdfNotes: List<DeckPdfNoteItem> = if (!ambiguousExist) {
            candidates
        } else {
            val knownPaperIds = buildSet {
                materialPaperIds.forEach { if (it.isNotBlank()) add(it.lowercase()) }
                runCatching { getLibraryPaperIdsCached() }.getOrDefault(emptySet()).forEach { add(it) }
            }
            if (knownPaperIds.isEmpty()) {
                candidates
            } else {
                candidates.mapNotNull { item ->
                    if (item.isWhitelisted) {
                        item
                    } else {
                        val file = runCatching { ensureDeckPdfNoteFile(item) }.getOrNull()
                        if (file == null) {
                            item
                        } else {
                            val sha = withContext(Dispatchers.IO) { computeFileSha256(file) }
                            if (sha in knownPaperIds) {
                                filteredCount++
                                null
                            } else {
                                item.copy(localFile = file)
                            }
                        }
                    }
                }
            }
        }

        return DeckSpeakerNotesBundle(
            slides = slides,
            pdfNotes = verifiedPdfNotes,
            htmlNotes = htmlCandidates,
            filteredOutPaperCount = filteredCount
        )
    }

    suspend fun ensureDeckPdfNoteFile(pdf: DeckPdfNoteItem): File {
        val local = pdf.localFile
        if (local != null && local.isFile && local.length() > 16L) return local
        val url = pdf.directUrl?.takeIf { it.isNotBlank() }
            ?: throw IllegalStateException("该 PDF 讲稿下载地址不可用。")
        val dest = cacheManager.exportPreviewPdfFile(currentOrigin(), currentUsername(), "deck_pdf_${pdf.key}")
        if (dest.isFile && dest.length() > 16L) return dest
        return network.downloadToFile(url, dest)
    }

    companion object {
        private val SCRIPT_NAME_REGEX = Regex(
            "讲稿|(?:^|[\\W_])(?:speaker[\\W_]+)?(?:notes?|script)(?:$|[\\W_])",
            RegexOption.IGNORE_CASE
        )

        fun isPdfAttachment(name: String, url: String = ""): Boolean {
            val n = name.trim().lowercase()
            val u = url.trim().lowercase().substringBefore('?')
            return n.endsWith(".pdf") || u.endsWith(".pdf")
        }

        fun isExplicitScriptPdfName(pathOrName: String): Boolean {
            val base = pathOrName.substringAfterLast('/').trim()
            val stem = base.substringBeforeLast('.')
            return stem.isNotEmpty() && SCRIPT_NAME_REGEX.containsMatchIn(stem)
        }

        fun isTaggedPaperPath(
            path: String,
            materialPaperPaths: Set<String> = emptySet(),
            notesPathOrUrl: String? = null
        ): Boolean {
            val normPath = path.trimStart('/').trim().lowercase()
            if (normPath.isEmpty()) return false
            if (isExplicitScriptPdfName(normPath)) return false

            val normNotes = notesPathOrUrl?.substringBefore('?')?.trimStart('/')?.trim()?.lowercase().orEmpty()
            if (normNotes.isNotEmpty() && (normNotes == normPath || normNotes.endsWith("/$normPath"))) {
                return false
            }

            if (normPath.startsWith("assets/papers/")) return true

            val normPaperSet = materialPaperPaths.map { it.trimStart('/').trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
            if (normPath in normPaperSet) return true
            val base = normPath.substringAfterLast('/')
            return base in normPaperSet
        }

        fun filterPdfAttachments(
            attachments: List<MaterialAttachmentDto>,
            materialPaperPaths: Set<String> = emptySet(),
            notesUrl: String? = null
        ): List<MaterialAttachmentDto> {
            val seen = mutableSetOf<String>()
            return attachments
                .filter { isPdfAttachment(it.name, it.url.ifBlank { it.downloadUrl }) }
                .filterNot { att ->
                    isTaggedPaperPath(
                        path = att.name.ifBlank { att.url.substringAfterLast('/').substringBefore('?') },
                        materialPaperPaths = materialPaperPaths,
                        notesPathOrUrl = notesUrl
                    )
                }
                .sortedBy { if (isExplicitScriptPdfName(it.name)) 0 else 1 }
                .filter { att ->
                    val base = att.name.substringAfterLast('/').trim().lowercase()
                        .ifBlank { att.url.substringAfterLast('/').substringBefore('?').lowercase() }
                    base.isNotEmpty() && seen.add(base)
                }
        }

        fun computeFileSha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(8192)
            file.inputStream().use { input ->
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    md.update(buf, 0, read)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }

    suspend fun deleteDraft(draftId: String): OkResponse =
        api.deleteDraft(draftId).also { invalidateListCaches() }

    suspend fun withdrawAndDeletePublishedMaterial(materialId: String, version: String): OkResponse {
        val effectiveVersion = version.ifBlank {
            api.getMaterials().firstOrNull { it.id == materialId }?.version.orEmpty()
        }
        if (effectiveVersion.isBlank()) {
            throw IllegalStateException("未获取到演示文稿版本号，请下拉刷新后重试。")
        }
        val withdrawn = api.withdrawMaterialToDraft(
            materialId = materialId,
            request = WithdrawMaterialRequest(version = effectiveVersion)
        )
        if (withdrawn.draftId.isBlank()) {
            throw IllegalStateException("已撤回但未返回草稿编号，请刷新列表后操作。")
        }
        return api.deleteDraft(withdrawn.draftId).also { invalidateListCaches() }
    }

    suspend fun unpublishMaterial(materialId: String, version: String): OkResponse {
        val effectiveVersion = version.ifBlank {
            api.getMaterials().firstOrNull { it.id == materialId }?.version.orEmpty()
        }
        if (effectiveVersion.isBlank()) {
            throw IllegalStateException("未获取到演示文稿版本号，请下拉刷新后重试。")
        }
        return api.setMaterialVisibility(
            materialId = materialId,
            request = MaterialVisibilityRequest(published = false, version = effectiveVersion)
        ).also { invalidateListCaches() }
    }

    suspend fun startPdfExport(isDraft: Boolean, targetId: String): PdfExportResponse =
        if (isDraft) api.startDraftPdfExport(targetId, ExportPdfRequest())
        else api.startPublishedPdfExport(targetId, ExportPdfRequest())

    suspend fun pollPdfExport(jobId: String): PdfExportResponse = api.getExportStatus(jobId)

    suspend fun downloadExportedPdf(downloadUrl: String, cacheKey: String): File {
        val dest = cacheManager.exportPreviewPdfFile(currentOrigin(), currentUsername(), cacheKey)
        if (dest.isFile && dest.length() > 16) return dest
        return network.downloadToFile(downloadUrl, dest)
    }

    suspend fun downloadStandaloneNotesPdf(notesUrl: String, materialId: String): File {
        val dest = cacheManager.exportPreviewPdfFile(currentOrigin(), currentUsername(), "notes_$materialId")
        if (dest.isFile && dest.length() > 16) return dest
        return network.downloadToFile(notesUrl, dest)
    }

    suspend fun exportDeckToPdf(
        isDraft: Boolean,
        targetId: String,
        onStatus: (String) -> Unit = {}
    ): File {
        var job = startPdfExport(isDraft = isDraft, targetId = targetId)
        var attempts = 0
        while ((job.state == "queued" || job.state == "rendering") && attempts < 45) {
            onStatus(job.message.ifBlank { "正在导出 PDF…" })
            delay(1200L)
            job = pollPdfExport(job.id)
            attempts++
        }
        val dl = job.downloadUrl
        if (job.state != "ready" || dl.isNullOrBlank()) {
            throw IllegalStateException(job.message.ifBlank { "PDF 导出超时，请稍后重试。" })
        }
        onStatus("正在下载演示 PDF…")
        val prefix = if (isDraft) "draft" else "published"
        val cacheKey = "${prefix}_${targetId}_${job.revision.ifBlank { job.version }.ifBlank { job.id }}"
        return downloadExportedPdf(dl, cacheKey)
    }

    fun cookiesForUrl(fullUrl: String): List<Cookie> {
        val parsed = fullUrl.toHttpUrlOrNull() ?: return emptyList()
        return network.cookieJar.loadForRequest(parsed)
    }

    suspend fun getStorageStats(): CacheStorageStats =
        cacheManager.getStorageStats(currentOrigin(), currentUsername(), tempDir)

    suspend fun listCachedFiles(): List<CachedFileItem> {
        val paperTitles = runCatching {
            api.getLiterature().papers.associate { it.id to it.title }
        }.getOrDefault(emptyMap())
        return cacheManager.listCachedFiles(
            origin = currentOrigin(),
            username = currentUsername(),
            tempDir = tempDir,
            paperTitlesById = paperTitles
        )
    }

    suspend fun deleteCachedFiles(paths: Collection<String>): Pair<Int, Long> =
        cacheManager.deleteCachedFiles(currentOrigin(), currentUsername(), tempDir, paths)

    suspend fun clearSpeakerCache() {
        cacheManager.clearSpeakerAndExportCache(currentOrigin(), currentUsername())
    }

    suspend fun clearAllAccountCache() {
        cacheManager.clearAllAccountCache(currentOrigin(), currentUsername(), tempDir)
    }

    suspend fun checkAndroidUpdate(): AndroidReleaseDto = api.getLatestAndroidRelease()

    suspend fun downloadAndroidUpdate(
        release: AndroidReleaseDto,
        onProgress: (downloadedBytes: Long, totalBytes: Long) -> Unit
    ): File {
        require(UpdateCheckLogic.isSafeApkFilename(release.filename)) { "安装包文件名格式异常" }
        val updatesDir = File(tempDir, "updates").apply { mkdirs() }
        val dest = File(updatesDir, release.filename)
        updatesDir.listFiles()?.forEach { existing ->
            if (existing.name != release.filename) {
                existing.delete()
            }
        }
        if (dest.isFile && release.sha256.isNotBlank() && withContext(Dispatchers.IO) { UpdateCheckLogic.verifySha256(dest, release.sha256) }) {
            val size = dest.length()
            onProgress(size, size)
            return dest
        }
        network.downloadToFileWithProgress(release.downloadUrl, dest, onProgress)
        if (release.sha256.isNotBlank()) {
            val valid = withContext(Dispatchers.IO) { UpdateCheckLogic.verifySha256(dest, release.sha256) }
            if (!valid) {
                dest.delete()
                throw IllegalStateException("安装包 SHA-256 校验失败，请重新下载。")
            }
        }
        return dest
    }

    // AI Assistant / Agent repository helpers
    override suspend fun getAgentCapabilities(): AgentCapabilitiesResponse =
        api.getAgentCapabilities()

    override suspend fun getAgentConversations(): List<AgentConversationSummary> =
        api.getAgentConversations().conversations

    override suspend fun deleteAgentConversation(conversationId: String): AgentDeleteResponse =
        api.deleteAgentConversation(conversationId)

    override suspend fun getAgentTask(taskId: String): AgentTaskDto =
        api.getAgentTask(taskId)

    override suspend fun getAgentConversation(taskId: String): AgentConversationDetailResponse =
        api.getAgentConversation(taskId)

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
        val body: JsonObject = AgentMessagePayloadBuilder.build(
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
        return api.sendAgentMessage(body)
    }

    override suspend fun cancelAgentTask(taskId: String): AgentTaskDto =
        api.cancelAgentTask(taskId)

    override suspend fun retryAgentTask(taskId: String, operationId: String): AgentTaskDto =
        api.retryAgentTask(taskId, AgentRetryRequest(operationId))

    override suspend fun getAgentFiles(): AgentFilesResponse =
        api.getAgentFiles()

    suspend fun uploadAgentFile(file: File, displayFileName: String, mimeType: String?): AgentFileDto =
        network.uploadAgentFile(file, displayFileName, mimeType)

    override suspend fun deleteAgentFile(fileId: String): AgentDeleteResponse =
        api.deleteAgentFile(fileId)

    override suspend fun createDraftPreview(draftId: String): DeckPreviewResponse =
        api.createDraftPreview(draftId)

    suspend fun createEmptyDraft(): CreateDraftResponse =
        network.createEmptyDraft().also { invalidateListCaches() }

    suspend fun uploadDraftFile(
        draftId: String,
        file: File,
        displayFileName: String,
        mimeType: String?,
        presentation: Boolean,
        onUploadProgress: (bytesWritten: Long, totalBytes: Long) -> Unit = { _, _ -> }
    ): DraftUploadResponse =
        network.uploadDraftFile(draftId, file, displayFileName, mimeType, presentation, onUploadProgress)
            .also { invalidateListCaches() }

    suspend fun startSpeakerSession(kind: String, targetId: String): StartSpeakerResponse =
        api.startSpeakerSession(StartSpeakerRequest(kind = kind, target = targetId))

    override suspend fun applyDraftHistory(draftId: String, direction: String, revision: String, operationId: String): JsonObject =
        api.applyDraftHistory(draftId, direction, DeckHistoryRequest(revision = revision, operationId = operationId))

    suspend fun downloadAgentArtifact(url: String, fileName: String, keyHint: String = ""): File {
        val safeName = fileName.replace("/", "_").replace("\\", "_").ifBlank { "artifact.bin" }
        val prefix = if (keyHint.isNotBlank()) "${keyHint.take(12)}_" else ""
        val dir = File(tempDir, "agent_artifacts").apply { mkdirs() }
        val dest = File(dir, "$prefix$safeName")
        if (dest.isFile && dest.length() > 0L) return dest
        return network.downloadToFile(url, dest)
    }

    fun openAgentStream(
        taskId: String,
        after: Int,
        onEvent: (AgentSseEvent) -> Unit,
        onFailure: (Throwable?) -> Unit,
        onClosed: () -> Unit
    ): EventSource = network.openAgentStream(taskId, after, onEvent, onFailure, onClosed)
}
