package space.nicart.watchbox.core.network

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.request.header
import io.ktor.serialization.kotlinx.json.json
import kotlinx.serialization.json.Json
import java.util.concurrent.TimeUnit

/**
 * Ktor client used for repository metadata and extension APK downloads.
 *
 * Deliberately separate from the OkHttp client the extensions use: that one
 * carries source cookies and a spoofed User-Agent, which have no business being
 * attached to plain repository requests.
 */
object HttpClientFactory {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        explicitNulls = false
        coerceInputValues = true
    }

    /**
     * Chrome UA sent on every first-party request.
     *
     * Only for plain metadata/repository requests, which carry no source session.
     * Extension requests use NetworkHelper's installed-WebView UA instead; the
     * browser and HTTP user agents must match to reuse Cloudflare clearance.
     */
    const val USER_AGENT: String =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
            "(KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"

    private fun baseClient(configure: HttpClient.() -> Unit = {}): HttpClient =
        HttpClient(OkHttp) {
            expectSuccess = false

            engine {
                config {
                    retryOnConnectionFailure(true)
                    connectTimeout(15, TimeUnit.SECONDS)
                    readTimeout(30, TimeUnit.SECONDS)
                    callTimeout(60, TimeUnit.SECONDS)
                    followRedirects(true)
                }
            }

            install(ContentNegotiation) { json(json) }

            install(HttpTimeout) {
                requestTimeoutMillis = 30_000
                connectTimeoutMillis = 15_000
                socketTimeoutMillis = 30_000
            }

            install(HttpRequestRetry) {
                retryOnServerErrors(maxRetries = 2)
                retryOnExceptionIf(maxRetries = 2) { _, cause ->
                    cause is java.io.IOException
                }
                exponentialDelay(base = 2.0, maxDelayMs = 4_000)
            }
        }.also(configure)

    /** Plain JSON/file client. No auth, no cookies. */
    fun createPlainClient(): HttpClient = baseClient().config {
        defaultRequest {
            header("Accept", "application/json")
            header("User-Agent", USER_AGENT)
        }
    }

    /**
     * Fast fail-over HTTP client for hero trailers: tight connect/read/request timeouts and
     * zero automatic retries so a hung primary provider immediately yields to the fallback
     * instead of stalling for 50–96 seconds.
     */
    fun createTrailerClient(): HttpClient = HttpClient(OkHttp) {
        expectSuccess = false

        engine {
            config {
                retryOnConnectionFailure(false)
                connectTimeout(4, TimeUnit.SECONDS)
                readTimeout(5, TimeUnit.SECONDS)
                callTimeout(6, TimeUnit.SECONDS)
                followRedirects(true)
            }
        }

        install(ContentNegotiation) { json(json) }

        install(HttpTimeout) {
            requestTimeoutMillis = 5_500
            connectTimeoutMillis = 4_000
            socketTimeoutMillis = 5_000
        }

        defaultRequest {
            header("Accept", "application/json")
            header("User-Agent", USER_AGENT)
        }
    }

}
