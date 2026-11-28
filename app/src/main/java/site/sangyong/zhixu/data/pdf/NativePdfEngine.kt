package site.sangyong.zhixu.data.pdf

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.Closeable
import java.io.File
import kotlin.math.roundToInt

/**
 * Pure native Android PdfRenderer wrapper (zero WebView).
 * Uses a Mutex because PdfRenderer allows only one open PdfRenderer.Page at a time.
 */
class NativePdfDocument(
    private val file: File
) : Closeable {

    private val mutex = Mutex()
    private val pfd: ParcelFileDescriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    private val renderer: PdfRenderer = PdfRenderer(pfd)

    val pageCount: Int get() = renderer.pageCount

    private val bitmapCache = object : LruCache<String, Bitmap>((Runtime.getRuntime().maxMemory() / 1024L / 8L).toInt().coerceIn(16_384, 48_000)) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount / 1024
    }

    suspend fun getPageAspectRatio(pageIndex0Based: Int): Float = withContext(Dispatchers.IO) {
        if (pageIndex0Based !in 0 until pageCount) return@withContext 0.75f
        mutex.withLock {
            renderer.openPage(pageIndex0Based).use { page ->
                if (page.height <= 0) 0.75f else page.width.toFloat() / page.height.toFloat()
            }
        }
    }

    suspend fun renderPage(pageIndex0Based: Int, targetWidthPx: Int): Bitmap = withContext(Dispatchers.IO) {
        require(pageIndex0Based in 0 until pageCount) { "PDF page index out of bounds: $pageIndex0Based / $pageCount" }
        val clampedWidth = targetWidthPx.coerceIn(240, 2400)
        val cacheKey = "${file.absolutePath}:$pageIndex0Based:$clampedWidth"
        bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }

        mutex.withLock {
            bitmapCache.get(cacheKey)?.let { if (!it.isRecycled) return@withContext it }
            renderer.openPage(pageIndex0Based).use { page ->
                val aspect = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                val targetHeight = (clampedWidth * aspect).roundToInt().coerceIn(240, 3200)
                val finalWidth = if (targetHeight == 3200) (3200f / aspect).roundToInt() else clampedWidth
                val bitmap = Bitmap.createBitmap(finalWidth, targetHeight, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                canvas.drawColor(Color.WHITE) // Preserve original paper white surface
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                bitmapCache.put(cacheKey, bitmap)
                bitmap
            }
        }
    }

    override fun close() {
        runCatching { renderer.close() }
        runCatching { pfd.close() }
        bitmapCache.evictAll()
    }
}
