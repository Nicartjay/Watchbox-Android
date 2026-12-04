package space.nicart.watchbox.core.system

import android.content.Context
import android.webkit.WebStorage
import android.webkit.WebView
import androidx.media3.common.util.UnstableApi
import coil.annotation.ExperimentalCoilApi
import coil.imageLoader
import eu.kanade.tachiyomi.network.NetworkHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.nicart.watchbox.ui.player.ProgressiveTempFile
import java.io.File

/** Breakdown of disk space used by WatchBox caches. */
data class CacheBreakdown(
    val imageBytes: Long = 0L,
    val webViewBytes: Long = 0L,
    val videoBytes: Long = 0L,
    val networkBytes: Long = 0L,
) {
    val totalBytes: Long get() = imageBytes + webViewBytes + videoBytes + networkBytes
}

/**
 * Measures and clears the app's caches (Coil images + TMDB artwork, WebView cache & site data,
 * temporary video files, and OkHttp network cache).
 */
class AppCacheManager(
    private val context: Context,
    private val networkHelper: NetworkHelper,
    private val clearArtworkCache: () -> Unit,
) {

    private val cacheDir: File get() = context.cacheDir
    private val imageCacheDir: File get() = cacheDir.resolve(IMAGE_CACHE_DIR)
    private val artworkCacheDir: File get() = cacheDir.resolve(ARTWORK_CACHE_DIR)
    private val sourcePreviewsDir: File get() = cacheDir.resolve(SOURCE_PREVIEWS_DIR)
    private val networkCacheDir: File get() = cacheDir.resolve(NETWORK_CACHE_DIR)
    private val webViewCacheDir: File get() = cacheDir.resolve(WEBVIEW_CACHE_DIR)
    private val chromiumWebViewCacheDir: File get() = cacheDir.resolve(CHROMIUM_WEBVIEW_CACHE_DIR)
    private val appWebViewDir: File get() = File(context.applicationInfo.dataDir, APP_WEBVIEW_DIR)

    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun measure(): CacheBreakdown = withContext(Dispatchers.IO) {
        CacheBreakdown(
            imageBytes = dirSize(imageCacheDir) +
                dirSize(artworkCacheDir) +
                dirSize(sourcePreviewsDir),
            webViewBytes = dirSize(webViewCacheDir) +
                dirSize(chromiumWebViewCacheDir) +
                dirSize(appWebViewDir),
            videoBytes = ProgressiveTempFile.cacheSize(cacheDir),
            networkBytes = dirSize(networkCacheDir),
        )
    }

    @OptIn(ExperimentalCoilApi::class)
    suspend fun clearImageCache() {
        runCatching { context.imageLoader.memoryCache?.clear() }
        withContext(Dispatchers.IO) {
            runCatching { context.imageLoader.diskCache?.clear() }
            clearArtworkCache()
            clearDirContents(sourcePreviewsDir)
        }
    }

    suspend fun clearWebViewCache() {
        withContext(Dispatchers.Main) {
            // Some TV devices ship without a WebView provider; guard every WebView API call.
            runCatching {
                WebView(context).apply {
                    clearCache(true)
                    clearFormData()
                    clearHistory()
                    destroy()
                }
            }
            runCatching { WebStorage.getInstance().deleteAllData() }
            runCatching {
                networkHelper.cookieJar.removeAll()
                networkHelper.cookieJar.flush()
            }
        }
        withContext(Dispatchers.IO) {
            clearDirContents(webViewCacheDir)
            clearDirContents(chromiumWebViewCacheDir)
            WEBVIEW_DATA_SUBPATHS.forEach { subpath ->
                val target = File(appWebViewDir, subpath)
                if (target.isDirectory) {
                    clearDirContents(target)
                } else if (target.isFile) {
                    runCatching { target.delete() }
                }
            }
        }
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun clearVideoCache() {
        withContext(Dispatchers.IO) {
            ProgressiveTempFile.clearStale(cacheDir)
        }
    }

    suspend fun clearAllCache() {
        clearImageCache()
        clearWebViewCache()
        clearVideoCache()
        withContext(Dispatchers.IO) {
            networkHelper.clearNetworkCache()
        }
    }

    private fun dirSize(dir: File): Long {
        if (!dir.exists()) return 0L
        if (dir.isFile) return dir.length()
        return runCatching {
            dir.walkBottomUp()
                .filter { it.isFile }
                .sumOf { it.length() }
        }.getOrDefault(0L)
    }

    private fun clearDirContents(dir: File) {
        if (!dir.isDirectory) return
        runCatching {
            dir.listFiles()?.forEach { child ->
                runCatching { child.deleteRecursively() }
            }
        }
    }

    companion object {
        const val IMAGE_CACHE_DIR = "image_cache"
        const val ARTWORK_CACHE_DIR = "artwork_cache"
        const val SOURCE_PREVIEWS_DIR = "source_previews"
        const val NETWORK_CACHE_DIR = "network_cache"
        private const val WEBVIEW_CACHE_DIR = "WebView"
        private const val CHROMIUM_WEBVIEW_CACHE_DIR = "org.chromium.android_webview"
        private const val APP_WEBVIEW_DIR = "app_webview"

        private val WEBVIEW_DATA_SUBPATHS = listOf(
            "Default/Cache",
            "Default/Code Cache",
            "Default/GPUCache",
            "Default/Service Worker",
            "Default/Local Storage",
            "Default/Session Storage",
            "Default/IndexedDB",
            "Default/WebStorage",
            "Default/Cookies",
            "Default/Cookies-journal",
            "ShaderCache",
        )
    }
}
