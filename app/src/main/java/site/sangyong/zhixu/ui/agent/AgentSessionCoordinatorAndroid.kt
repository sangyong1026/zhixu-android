package site.sangyong.zhixu.ui.agent

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import site.sangyong.zhixu.data.model.AgentFileDto
import site.sangyong.zhixu.data.network.ZhixuNetworkClient
import site.sangyong.zhixu.data.repository.PreparedUploadFile
import java.io.File

/**
 * Android-specific convenience extensions bridging Uri / java.io.File onto the KMP AgentSessionCoordinator.
 */
fun AgentSessionCoordinator.uploadAndAttachUris(
    context: Context,
    uris: List<Uri>,
    startNewIfBusy: Boolean = false
) {
    uploadAndAttachPrepared(
        itemCount = uris.size,
        startNewIfBusy = startNewIfBusy,
        prepareAt = { index ->
            withContext(Dispatchers.IO) { copyUriToTemp(context, uris[index]) }
        },
        cleanup = { prepared ->
            runCatching { File(prepared.localPath).delete() }
        }
    )
}

suspend fun AgentSessionCoordinator.requestPdfDraftPreview(draftId: String): Pair<String, File> {
    val (title, path) = requestPdfDraftPreviewPath(draftId)
    return title to File(path)
}

suspend fun AgentSessionCoordinator.downloadArtifactToCache(
    file: AgentFileDto,
    keyHint: String = ""
): File = File(downloadArtifactToCachePath(file, keyHint))

suspend fun AgentSessionCoordinator.downloadCsvMeanResult(taskId: String): File =
    File(downloadCsvMeanResultPath(taskId))

private fun copyUriToTemp(context: Context, uri: Uri): PreparedUploadFile {
    val cr = context.contentResolver
    val mime = cr.getType(uri)
    var name = ""
    cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) name = cursor.getString(idx).orEmpty()
        }
    }
    if (name.isBlank()) {
        val extFromMime = mime?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) }
        name = if (!extFromMime.isNullOrBlank()) "shared_${System.currentTimeMillis()}.$extFromMime"
        else "file_${System.currentTimeMillis()}"
    } else if (!name.contains('.') && !mime.isNullOrBlank()) {
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        if (!extFromMime.isNullOrBlank()) name = "$name.$extFromMime"
    }

    val dir = File(context.cacheDir, "agent_uploads").apply { mkdirs() }
    val out = File(dir, "upload_${System.currentTimeMillis()}_${name.replace("/", "_")}")
    var total = 0L
    cr.openInputStream(uri)?.use { input ->
        out.outputStream().use { output ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val read = input.read(buf)
                if (read <= 0) break
                total += read
                if (total > ZhixuNetworkClient.AGENT_MAX_FILE_BYTES) {
                    out.delete()
                    throw IllegalArgumentException("单个附件大小不能超过 10 MB。")
                }
                output.write(buf, 0, read)
            }
        }
    } ?: throw IllegalStateException("无法读取所选文件。")
    return PreparedUploadFile(localPath = out.absolutePath, displayName = name, mimeType = mime)
}
