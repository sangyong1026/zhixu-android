package site.sangyong.zhixu.core.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import java.io.File
import java.security.MessageDigest

object UpdateCheckLogic {
    private val safeApkRegex = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,120}\\.apk$")

    fun isSafeApkFilename(filename: String): Boolean = safeApkRegex.matches(filename)

    fun isUpdateAvailable(currentVersionCode: Int, remote: AndroidReleaseDto): Boolean =
        remote.available &&
            remote.versionCode > currentVersionCode &&
            isSafeApkFilename(remote.filename) &&
            remote.downloadUrl.isNotBlank()

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        val buf = ByteArray(16 * 1024)
        file.inputStream().use { input ->
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun verifySha256(file: File, expectedHex: String): Boolean {
        val cleaned = expectedHex.trim().lowercase()
        if (cleaned.isEmpty()) return true
        if (!file.isFile) return false
        return sha256Hex(file) == cleaned
    }
}

sealed class InstallLaunchResult {
    data object Launched : InstallLaunchResult()
    data object PermissionRequired : InstallLaunchResult()
}

fun launchApkInstall(context: Context, apkFile: File): InstallLaunchResult {
    if (!context.packageManager.canRequestPackageInstalls()) {
        val permIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(permIntent)
        return InstallLaunchResult.PermissionRequired
    }

    val contentUri = FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        apkFile
    )
    val installIntent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(contentUri, "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(installIntent)
    return InstallLaunchResult.Launched
}
