package space.nicart.watchbox.download

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener

/**
 * Wraps a data source so an expired credential is re-signed rather than fatal.
 *
 * Extensions sign their stream URLs and hand back a credential good for roughly two
 * minutes. On a 401 or 403 this asks [reResolve] for a fresh URL for the same episode and
 * quality, then reissues the request against it from the same byte offset.
 *
 * Unlike a one-shot latch, consecutive refresh failures are bounded ([MAX_CONSECUTIVE_REFRESHES])
 * and automatically reset whenever bytes are successfully read — so a multi-gigabyte file can
 * refresh its signed URL repeatedly over a long download while a permanently broken 403 still
 * fails fast.
 */
@UnstableApi
class ReResolvingDataSource(
    private val upstream: HttpDataSource,
    private val reResolve: (String) -> ResolvedStream?,
    /** Cached headers for a download, read without touching the network. */
    private val headersFor: (String) -> Map<String, String>,
) : DataSource {

    private var consecutiveRefreshes = 0
    private var bytesSinceLastRefresh = 0L

    override fun addTransferListener(transferListener: TransferListener) {
        upstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val prepared = dataSpec.key
            ?.let(headersFor)
            ?.takeIf { it.isNotEmpty() }
            ?.let { dataSpec.withRequestHeaders(it) }
            ?: dataSpec

        return try {
            val len = upstream.open(prepared)
            len
        } catch (error: HttpDataSource.InvalidResponseCodeException) {
            if (!isCredentialFailure(error.responseCode)) throw error

            if (bytesSinceLastRefresh > 0L) {
                consecutiveRefreshes = 0
                bytesSinceLastRefresh = 0L
            }
            if (consecutiveRefreshes >= MAX_CONSECUTIVE_REFRESHES) throw error

            consecutiveRefreshes++
            val key = dataSpec.key ?: throw error
            val fresh = reResolve(key) ?: throw error

            upstream.open(
                prepared
                    .buildUpon()
                    .setUri(Uri.parse(fresh.url))
                    .build()
                    .withRequestHeaders(fresh.headers),
            )
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val read = upstream.read(buffer, offset, length)
        if (read > 0) {
            bytesSinceLastRefresh += read
            if (bytesSinceLastRefresh >= PROGRESS_RESET_BYTES) {
                consecutiveRefreshes = 0
            }
        }
        return read
    }

    override fun getUri(): Uri? = upstream.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        upstream.close()
    }

    private fun isCredentialFailure(code: Int): Boolean = code == 401 || code == 403

    /** A freshly resolved stream: a live URL and the headers that make it work. */
    data class ResolvedStream(val url: String, val headers: Map<String, String>)

    @UnstableApi
    class Factory(
        private val upstreamFactory: HttpDataSource.Factory,
        private val reResolve: (String) -> ResolvedStream?,
        private val headersFor: (String) -> Map<String, String>,
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource =
            ReResolvingDataSource(upstreamFactory.createDataSource(), reResolve, headersFor)
    }

    companion object {
        private const val MAX_CONSECUTIVE_REFRESHES = 2
        private const val PROGRESS_RESET_BYTES = 64 * 1024L
    }
}
