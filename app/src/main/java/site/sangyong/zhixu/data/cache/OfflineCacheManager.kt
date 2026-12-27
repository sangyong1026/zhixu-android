package site.sangyong.zhixu.data.cache

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

enum class CacheCategory(val label: String, val description: String) {
    OFFLINE_PAPERS("离线论文", "手动缓存供无网阅读的论文 PDF"),
    SPEAKER_NOTES("讲稿缓存", "同步讲稿与逐页讲稿自动缓存的 PDF"),
    DECK_EXPORTS("演示 PDF 预览", "演示文稿导出或伴随讲稿预览缓存"),
    TEMP_FILES("临时与安装包缓存", "在线阅览临时文件、导出分享图/MD、OTA 安装包与助手产物")
}

data class CachedFileItem(
    val path: String,
    val category: CacheCategory,
    val displayName: String,
    val subtitle: String,
    val sizeBytes: Long,
    val lastModifiedMs: Long
)

data class CacheStorageStats(
    val paperCount: Int,
    val paperBytes: Long,
    val speakerCount: Int,
    val speakerBytes: Long,
    val exportCount: Int,
    val exportBytes: Long,
    val tempCount: Int = 0,
    val tempBytes: Long = 0L
) {
    val totalBytes: Long get() = paperBytes + speakerBytes + exportBytes + tempBytes
}

/**
 * Account-isolated offline storage manager.
 * Stores files strictly scoped to sha256(origin + ":" + username) so switching accounts never leaks private data.
 */
class OfflineCacheManager(private val rootFilesDir: File) {

    private val accountRootCache = ConcurrentHashMap<String, File>()
    private val paperIndexCache = ConcurrentHashMap<String, MutableSet<String>>()

    private fun identityOf(origin: String, username: String?): String =
        "${origin.trimEnd('/')}:${username?.trim()?.lowercase().orEmpty()}"

    fun accountRoot(origin: String, username: String?): File {
        val identity = identityOf(origin, username)
        return accountRootCache.getOrPut(identity) {
            val hash = sha256Hex(identity).take(24)
            File(rootFilesDir, "offline/$hash").apply { mkdirs() }
        }
    }

    private fun ensurePaperIndex(origin: String, username: String?): MutableSet<String> {
        val identity = identityOf(origin, username)
        return paperIndexCache.getOrPut(identity) {
            val set = ConcurrentHashMap.newKeySet<String>()
            val dir = File(accountRoot(origin, username), "papers")
            if (dir.isDirectory) {
                dir.listFiles { f -> f.isFile && f.name.endsWith(".pdf") && f.length() > 16 }
                    ?.forEach { set.add(it.name) }
            }
            set
        }
    }

    fun markPaperCached(origin: String, username: String?, paperId: String) {
        ensurePaperIndex(origin, username).add("${safeKey(paperId)}.pdf")
    }

    fun paperFile(origin: String, username: String?, paperId: String): File {
        val dir = File(accountRoot(origin, username), "papers").apply { mkdirs() }
        return File(dir, "${safeKey(paperId)}.pdf")
    }

    fun isPaperCached(origin: String, username: String?, paperId: String): Boolean {
        return ensurePaperIndex(origin, username).contains("${safeKey(paperId)}.pdf")
    }

    suspend fun deletePaperCache(origin: String, username: String?, paperId: String): Boolean =
        withContext(Dispatchers.IO) {
            val f = paperFile(origin, username, paperId)
            val removed = !f.exists() || f.delete()
            if (removed) {
                paperIndexCache[identityOf(origin, username)]?.remove("${safeKey(paperId)}.pdf")
            }
            removed
        }

    fun speakerPdfFile(origin: String, username: String?, sourceId: String, revision: Int): File {
        val dir = File(accountRoot(origin, username), "speaker").apply { mkdirs() }
        return File(dir, "${safeKey(sourceId)}_r$revision.pdf")
    }

    fun latestCachedSpeakerPdf(origin: String, username: String?, sourceId: String): File? {
        val dir = File(accountRoot(origin, username), "speaker")
        if (!dir.isDirectory) return null
        val prefix = "${safeKey(sourceId)}_"
        return dir.listFiles { f -> f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".pdf") && f.length() > 16 }
            ?.maxByOrNull { it.lastModified() }
    }

    fun speakerHtmlFile(origin: String, username: String?, sourceId: String, revision: Int): File {
        val dir = File(accountRoot(origin, username), "speaker").apply { mkdirs() }
        return File(dir, "${safeKey(sourceId)}_r$revision.html")
    }

    fun latestCachedSpeakerHtml(origin: String, username: String?, sourceId: String): File? {
        val dir = File(accountRoot(origin, username), "speaker")
        if (!dir.isDirectory) return null
        val prefix = "${safeKey(sourceId)}_"
        return dir.listFiles { f -> f.isFile && f.name.startsWith(prefix) && f.name.endsWith(".html") && f.length() > 16 }
            ?.maxByOrNull { it.lastModified() }
    }

    fun exportPreviewPdfFile(origin: String, username: String?, key: String): File {
        val dir = File(accountRoot(origin, username), "exports").apply { mkdirs() }
        return File(dir, "${safeKey(key)}.pdf")
    }

    fun exportPreviewHtmlFile(origin: String, username: String?, key: String): File {
        val dir = File(accountRoot(origin, username), "exports").apply { mkdirs() }
        return File(dir, "${safeKey(key)}.html")
    }

    suspend fun getStorageStats(origin: String, username: String?, tempDir: File? = null): CacheStorageStats = withContext(Dispatchers.IO) {
        val root = accountRoot(origin, username)
        val papers = dirStats(File(root, "papers"))
        val speaker = dirStats(File(root, "speaker"))
        val exports = dirStats(File(root, "exports"))
        val temp = tempSubdirs(tempDir).fold(0 to 0L) { acc, dir ->
            val st = dirStats(dir)
            (acc.first + st.first) to (acc.second + st.second)
        }
        CacheStorageStats(
            paperCount = papers.first,
            paperBytes = papers.second,
            speakerCount = speaker.first,
            speakerBytes = speaker.second,
            exportCount = exports.first,
            exportBytes = exports.second,
            tempCount = temp.first,
            tempBytes = temp.second
        )
    }

    suspend fun listCachedFiles(
        origin: String,
        username: String?,
        tempDir: File? = null,
        paperTitlesById: Map<String, String> = emptyMap()
    ): List<CachedFileItem> = withContext(Dispatchers.IO) {
        val root = accountRoot(origin, username)
        val items = mutableListOf<CachedFileItem>()

        fun listFilesIn(dir: File): List<File> =
            if (dir.isDirectory) {
                dir.listFiles { f -> f.isFile && !f.name.endsWith(".part") }?.toList().orEmpty()
            } else {
                emptyList()
            }

        listFilesIn(File(root, "papers")).forEach { f ->
            val pid = f.nameWithoutExtension
            val title = paperTitlesById[pid]?.takeIf { it.isNotBlank() } ?: "论文 ${pid.take(12)}…"
            items.add(
                CachedFileItem(
                    path = f.absolutePath,
                    category = CacheCategory.OFFLINE_PAPERS,
                    displayName = title,
                    subtitle = "离线 PDF · ${f.name}",
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified()
                )
            )
        }

        listFilesIn(File(root, "speaker")).forEach { f ->
            items.add(
                CachedFileItem(
                    path = f.absolutePath,
                    category = CacheCategory.SPEAKER_NOTES,
                    displayName = f.name,
                    subtitle = "同步讲稿缓存",
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified()
                )
            )
        }

        listFilesIn(File(root, "exports")).forEach { f ->
            val isNote = f.name.startsWith("speaker_note_") || f.name.startsWith("speaker_bundle_") ||
                f.name.startsWith("notes_") || f.name.startsWith("deck_pdf_") || f.name.startsWith("speaker_html_")
            items.add(
                CachedFileItem(
                    path = f.absolutePath,
                    category = CacheCategory.DECK_EXPORTS,
                    displayName = if (isNote) "讲稿缓存 · ${f.name}" else "演示预览 · ${f.name}",
                    subtitle = "本地预览缓存",
                    sizeBytes = f.length(),
                    lastModifiedMs = f.lastModified()
                )
            )
        }

        if (tempDir != null) {
            listFilesIn(File(tempDir, "online_papers")).forEach { f ->
                val prefix = f.nameWithoutExtension
                val matchedTitle = paperTitlesById.entries.firstOrNull { (id, _) ->
                    id.take(32) == prefix || id == prefix
                }?.value
                items.add(
                    CachedFileItem(
                        path = f.absolutePath,
                        category = CacheCategory.TEMP_FILES,
                        displayName = matchedTitle ?: "在线临时论文 · ${f.name}",
                        subtitle = "在线阅读临时缓存",
                        sizeBytes = f.length(),
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
            listFilesIn(File(tempDir, "updates")).forEach { f ->
                items.add(
                    CachedFileItem(
                        path = f.absolutePath,
                        category = CacheCategory.TEMP_FILES,
                        displayName = "安装包 · ${f.name}",
                        subtitle = "OTA 下载安装包",
                        sizeBytes = f.length(),
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
            listFilesIn(File(tempDir, "exports")).forEach { f ->
                items.add(
                    CachedFileItem(
                        path = f.absolutePath,
                        category = CacheCategory.TEMP_FILES,
                        displayName = "导出文件 · ${f.name}",
                        subtitle = "分享导出临时文件",
                        sizeBytes = f.length(),
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
            listFilesIn(File(tempDir, "agent_artifacts")).forEach { f ->
                items.add(
                    CachedFileItem(
                        path = f.absolutePath,
                        category = CacheCategory.TEMP_FILES,
                        displayName = "助手产物 · ${f.name}",
                        subtitle = "助手下载文件",
                        sizeBytes = f.length(),
                        lastModifiedMs = f.lastModified()
                    )
                )
            }
        }

        items.sortedWith(compareBy<CachedFileItem> { it.category.ordinal }.thenByDescending { it.sizeBytes })
    }

    suspend fun deleteCachedFiles(
        origin: String,
        username: String?,
        tempDir: File? = null,
        paths: Collection<String>
    ): Pair<Int, Long> = withContext(Dispatchers.IO) {
        if (paths.isEmpty()) return@withContext 0 to 0L
        val allowedRoots = buildList {
            add(accountRoot(origin, username).canonicalFile)
            tempSubdirs(tempDir).forEach { add(it.canonicalFile) }
        }
        var deletedCount = 0
        var freedBytes = 0L
        paths.distinct().forEach { rawPath ->
            val target = File(rawPath).canonicalFile
            val insideAllowed = allowedRoots.any { root ->
                target.path.startsWith(root.path + File.separator)
            }
            if (insideAllowed && target.isFile) {
                val len = target.length()
                if (target.delete()) {
                    deletedCount++
                    freedBytes += len
                    if (target.parentFile?.name == "papers") {
                        paperIndexCache[identityOf(origin, username)]?.remove(target.name)
                    }
                }
            }
        }
        deletedCount to freedBytes
    }

    suspend fun clearSpeakerAndExportCache(origin: String, username: String?) = withContext(Dispatchers.IO) {
        val root = accountRoot(origin, username)
        File(root, "speaker").deleteRecursively()
        File(root, "exports").deleteRecursively()
    }

    suspend fun clearAllAccountCache(origin: String, username: String?, tempDir: File? = null) = withContext(Dispatchers.IO) {
        val identity = identityOf(origin, username)
        paperIndexCache.remove(identity)
        accountRoot(origin, username).deleteRecursively()
        accountRootCache.remove(identity)
        tempSubdirs(tempDir).forEach { it.deleteRecursively() }
    }

    private fun tempSubdirs(tempDir: File?): List<File> {
        if (tempDir == null) return emptyList()
        return listOf("online_papers", "agent_artifacts", "exports", "updates").map { File(tempDir, it) }
    }

    private fun dirStats(dir: File): Pair<Int, Long> {
        if (!dir.isDirectory) return 0 to 0L
        val files = dir.listFiles { f -> f.isFile && !f.name.endsWith(".part") } ?: return 0 to 0L
        return files.size to files.sumOf { it.length() }
    }

    private fun safeKey(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9._-]"), "_")

    private fun sha256Hex(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        fun formatBytes(bytes: Long): String {
            if (bytes < 1024) return "$bytes B"
            val kb = bytes / 1024.0
            if (kb < 1024) return "%.1f KB".format(kb)
            val mb = kb / 1024.0
            return "%.1f MB".format(mb)
        }
    }
}
