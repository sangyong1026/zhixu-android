package site.sangyong.zhixu.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import site.sangyong.zhixu.data.model.AndroidReleaseDto
import java.io.File
import java.nio.file.Files

class AppUpdateUtilsTest {

    @Test
    fun `update check detects higher version code with safe filename`() {
        val remoteNewer = AndroidReleaseDto(
            available = true,
            versionCode = 3,
            versionName = "0.2.0",
            filename = "zhixu-0.2.0-vc3.apk",
            downloadUrl = "/api/app/android/download/zhixu-0.2.0-vc3.apk"
        )
        assertTrue(UpdateCheckLogic.isUpdateAvailable(currentVersionCode = 2, remote = remoteNewer))
        assertFalse(UpdateCheckLogic.isUpdateAvailable(currentVersionCode = 3, remote = remoteNewer))
        assertFalse(UpdateCheckLogic.isUpdateAvailable(currentVersionCode = 4, remote = remoteNewer))

        assertFalse(
            UpdateCheckLogic.isUpdateAvailable(
                currentVersionCode = 1,
                remote = remoteNewer.copy(available = false)
            )
        )
        assertFalse(
            UpdateCheckLogic.isUpdateAvailable(
                currentVersionCode = 1,
                remote = remoteNewer.copy(filename = "../evil.apk")
            )
        )
    }

    @Test
    fun `safe apk filename rejects traversal and non apk extensions`() {
        assertTrue(UpdateCheckLogic.isSafeApkFilename("zhixu-0.1.0-vc2.apk"))
        assertFalse(UpdateCheckLogic.isSafeApkFilename("../zhixu.apk"))
        assertFalse(UpdateCheckLogic.isSafeApkFilename("sub/zhixu.apk"))
        assertFalse(UpdateCheckLogic.isSafeApkFilename(".hidden.apk"))
        assertFalse(UpdateCheckLogic.isSafeApkFilename("zhixu.zip"))
    }

    @Test
    fun `sha256 verification matches exact file digest`() {
        val tmp = Files.createTempFile("zhixu_apk_test", ".apk").toFile()
        try {
            tmp.writeBytes("zhixu-release-payload".toByteArray())
            val digest = UpdateCheckLogic.sha256Hex(tmp)
            assertEquals(64, digest.length)
            assertTrue(UpdateCheckLogic.verifySha256(tmp, digest.uppercase()))
            assertTrue(UpdateCheckLogic.verifySha256(tmp, ""))
            assertFalse(UpdateCheckLogic.verifySha256(tmp, "0".repeat(64)))
        } finally {
            tmp.delete()
        }
    }
}
