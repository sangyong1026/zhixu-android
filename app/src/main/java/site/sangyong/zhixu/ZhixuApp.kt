package site.sangyong.zhixu

import android.app.Application
import android.graphics.Bitmap
import android.os.Build
import android.os.Process
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.launch
import site.sangyong.zhixu.core.platform.AndroidLatexInit
import site.sangyong.zhixu.core.push.PushSyncManager
import site.sangyong.zhixu.core.push.ZhixuNotificationHelper
import site.sangyong.zhixu.data.cache.OfflineCacheManager
import site.sangyong.zhixu.data.network.PrefsAuthStateStore
import site.sangyong.zhixu.data.network.ZhixuNetworkClient
import site.sangyong.zhixu.data.pdf.PdfBoxTextExtractor
import site.sangyong.zhixu.data.prefs.AppPreferences
import site.sangyong.zhixu.data.repository.ZhixuRepository
import site.sangyong.zhixu.ui.agent.AgentSessionCoordinator
import java.io.File

class ZhixuApp : Application(), ImageLoaderFactory {

    lateinit var prefs: AppPreferences
        private set

    lateinit var authStore: PrefsAuthStateStore
        private set

    lateinit var network: ZhixuNetworkClient
        private set

    lateinit var cacheManager: OfflineCacheManager
        private set

    lateinit var repo: ZhixuRepository
        private set

    lateinit var pushSyncManager: PushSyncManager
        private set

    lateinit var agentCoordinator: AgentSessionCoordinator
        private set

    val unauthorizedSignal = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private val appInitScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && Process.isIsolated()) {
            return
        }
        ZhixuNotificationHelper.ensureChannels(this)
        prefs = AppPreferences(this)
        authStore = PrefsAuthStateStore(prefs, unauthorizedSignal)
        network = ZhixuNetworkClient(authStore, cacheDir = cacheDir)
        cacheManager = OfflineCacheManager(filesDir)
        repo = ZhixuRepository(
            network = network,
            prefs = prefs,
            cacheManager = cacheManager,
            tempDir = cacheDir
        )
        pushSyncManager = PushSyncManager(this, repo)
        agentCoordinator = AgentSessionCoordinator(
            repo = repo,
            onBackgroundTaskFinished = { banner -> pushSyncManager.notifyLocalAgentCompletion(banner) }
        )
        PdfBoxTextExtractor.registerContext(this)
        AndroidLatexInit.registerContext(this)
        appInitScope.launch {
            runCatching { PdfBoxTextExtractor.ensureInitialized(this@ZhixuApp) }
            runCatching { AndroidLatexInit.ensureInitialized() }
        }
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .okHttpClient(network.okHttpClient)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "coil_image_cache"))
                    .maxSizeBytes(120L * 1024L * 1024L)
                    .build()
            }
            .respectCacheHeaders(false)
            .allowHardware(true)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .crossfade(120)
            .build()
    }
}
