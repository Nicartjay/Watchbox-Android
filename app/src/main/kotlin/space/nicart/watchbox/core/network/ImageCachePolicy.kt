package space.nicart.watchbox.core.network

import coil.intercept.Interceptor
import coil.request.CachePolicy
import coil.request.ErrorResult
import coil.request.ImageResult
import coil.request.SuccessResult
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Daily refresh window (24 hours) shared by image disk caching and artwork metadata caching.
 *
 * Within this window, Coil and the artwork cache serve directly from local cache without hitting
 * the network. Once older than 24 hours, entries automatically revalidate or refresh from the
 * internet so updated posters and backdrops stay current.
 */
val DAILY_CACHE_SECONDS: Long = TimeUnit.DAYS.toSeconds(1)
val DAILY_CACHE_MILLIS: Long = TimeUnit.DAYS.toMillis(1)
val WEEKLY_CACHE_SECONDS: Long = TimeUnit.DAYS.toSeconds(7)
val WEEKLY_CACHE_MILLIS: Long = TimeUnit.DAYS.toMillis(7)
/** Immutable TMDB/extension artwork stays cached on disk for 30 days for instant cold starts. */
val IMAGE_DISK_CACHE_SECONDS: Long = TimeUnit.DAYS.toSeconds(30)

/**
 * Normalises HTTP cache headers on image responses so Coil's disk cache stores every image
 * locally for a full 24 hours regardless of upstream `no-cache`, short `max-age`, or CDN `Age`
 * headers, then refreshes daily.
 *
 * Upstream `Age` and `Date` headers are stripped intentionally: CDNs like Cloudflare frequently
 * report `Age` values of days or weeks from their edge caches, which would make Coil treat a
 * freshly downloaded image as already expired under a 24-hour `max-age`.
 */
class DailyImageCacheInterceptor : okhttp3.Interceptor {

    override fun intercept(chain: okhttp3.Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful && response.code != 304) return response

        return response.newBuilder()
            .removeHeader("Pragma")
            .removeHeader("Expires")
            .removeHeader("Age")
            .removeHeader("Date")
            .removeHeader("Cache-Control")
            .header("Cache-Control", "public, max-age=$IMAGE_DISK_CACHE_SECONDS")
            .build()
    }
}

/**
 * Falls back to a stale disk-cached image when a daily refresh fails due to a network error.
 *
 * Keeps previously viewed posters and backdrops visible offline even after the 24-hour freshness
 * window has elapsed.
 */
class StaleOnErrorImageInterceptor : Interceptor {

    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val result = chain.proceed(request)
        if (result !is ErrorResult) return result
        if (result.throwable !is IOException) return result
        if (!request.networkCachePolicy.readEnabled || !request.diskCachePolicy.readEnabled) {
            return result
        }

        val offlineRequest = request.newBuilder()
            .networkCachePolicy(CachePolicy.DISABLED)
            .setHeader("Cache-Control", "only-if-cached, max-stale=${Int.MAX_VALUE}")
            .build()

        val fallback = chain.proceed(offlineRequest)
        return if (fallback is SuccessResult) fallback else result
    }
}

/**
 * One-time migration for pre-existing Coil image caches written before daily refresh headers
 * were enforced. Legacy entries often carry year-long `max-age` or large CDN `Age` headers;
 * clearing them once ensures all cached images follow the 24-hour policy cleanly.
 */
fun ensureDailyImageCachePolicy(cacheDir: File, imageCacheDir: File) {
    val marker = cacheDir.resolve(POLICY_MARKER)
    if (marker.exists()) return
    runCatching {
        if (imageCacheDir.exists()) {
            imageCacheDir.deleteRecursively()
        }
        cacheDir.mkdirs()
        marker.writeText("v1")
    }
}

private const val POLICY_MARKER = "image_cache_policy.v1"
