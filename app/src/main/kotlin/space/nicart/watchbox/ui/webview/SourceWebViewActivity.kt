package space.nicart.watchbox.ui.webview

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.util.UnstableApi
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.network.cloudflareWebViewUrl
import eu.kanade.tachiyomi.network.configureForSource
import eu.kanade.tachiyomi.network.toWebViewHeaders
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import space.nicart.watchbox.R
import space.nicart.watchbox.WatchBoxApplication
import space.nicart.watchbox.core.ui.WatchBoxTheme
import space.nicart.watchbox.core.ui.adaptiveFocus
import space.nicart.watchbox.core.ui.rememberFocusInteraction
import space.nicart.watchbox.core.ui.wb
import space.nicart.watchbox.data.local.AppSettings
import space.nicart.watchbox.ui.components.WbBackButton

/** An internal, user-operated browser sharing the extensions' cookie store and UA. */
@UnstableApi
class SourceWebViewActivity : ComponentActivity() {

    private lateinit var network: NetworkHelper
    private var targetUrl: HttpUrl? = null
    private var initialClearance: String? = null
    private var clearanceDetectedAtMs: Long = 0L
    private var finished = false
    private val mainHandler = Handler(Looper.getMainLooper())
    private val verificationWatcher = object : Runnable {
        override fun run() {
            if (finished) return
            if (!checkVerificationCompleted()) {
                mainHandler.postDelayed(this, VERIFY_POLL_INTERVAL_MS)
            }
        }
    }
    private var webView: WebView? = null
    private var currentUrl by mutableStateOf("")
    private var loading by mutableStateOf(true)
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val url = intent.getStringExtra(URL)?.toHttpUrlOrNull()
        if (url == null) {
            finish()
            return
        }
        val container = (application as WatchBoxApplication).container
        network = container.networkHelper
        targetUrl = url
        initialClearance = currentClearance(url)
        val headers = Headers.Builder().apply {
            val names = intent.getStringArrayListExtra(HEADER_NAMES).orEmpty()
            val values = intent.getStringArrayListExtra(HEADER_VALUES).orEmpty()
            names.zip(values).forEach { (name, value) -> add(name, value) }
        }.build()
        currentUrl = url.toString()

        try {
            val view = WebView(this)
            webView = view
            view.apply {
                configureForSource(headers["User-Agent"] ?: network.defaultUserAgentProvider())
                webViewClient = object : WebViewClient() {
                    override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                        currentUrl = url
                        loading = true
                        error = null
                    }

                    override fun onPageFinished(view: WebView, url: String) {
                        currentUrl = url
                        loading = false
                        network.cookieJar.flush()
                        checkVerificationCompleted()
                    }

                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                        request.url.scheme !in setOf("http", "https")

                    override fun onReceivedError(
                        view: WebView,
                        request: WebResourceRequest,
                        error: WebResourceError,
                    ) {
                        if (request.isForMainFrame) {
                            this@SourceWebViewActivity.error = error.description.toString()
                            loading = false
                        }
                    }

                    override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                        (view.parent as? ViewGroup)?.removeView(view)
                        webView = null
                        view.destroy()
                        loading = false
                        error = getString(R.string.source_webview_renderer_error)
                        return true
                    }
                }
                loadUrl(url.toString(), headers.toWebViewHeaders())
            }
            mainHandler.postDelayed(verificationWatcher, VERIFY_POLL_INTERVAL_MS)
        } catch (failure: Throwable) {
            if (failure !is Exception && failure !is LinkageError) throw failure
            webView?.destroy()
            webView = null
            Toast.makeText(this, R.string.source_webview_unavailable, Toast.LENGTH_LONG).show()
            finish()
            return
        }

        setContent {
            val settings by container.store.settings.collectAsStateWithLifecycle(initialValue = AppSettings())
            WatchBoxTheme(
                appTheme = settings.theme,
                customPalette = settings.activeCustomPalette,
                uiScale = settings.uiScale,
                posterScale = settings.posterScale,
            ) {
                val tokens = MaterialTheme.wb
                BackHandler {
                    if (webView?.canGoBack() == true) webView?.goBack() else finishCancelled()
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .background(tokens.colors.background)
                        .safeDrawingPadding(),
                ) {
                    val onBack = {
                        if (webView?.canGoBack() == true) webView?.goBack() else finishCancelled()
                    }
                    val onReload = { webView?.reload() }
                    val onClearCookies = {
                        currentUrl.toHttpUrlOrNull()?.let {
                            network.cookieJar.remove(it)
                            targetUrl?.let { target -> network.cookieJar.remove(target) }
                            network.cookieJar.flush()
                            initialClearance = null
                            clearanceDetectedAtMs = 0L
                            webView?.reload()
                        }
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(tokens.colors.surfaceElevated),
                    ) {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                        ) {
                            val isWide = maxWidth >= 600.dp
                            if (isWide) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    WbBackButton(
                                        onClick = { onBack() },
                                        size = 38.dp,
                                        background = tokens.colors.surfaceCard,
                                    )
                                    WebViewAddressBar(
                                        url = currentUrl,
                                        modifier = Modifier.weight(1f),
                                    )
                                    WebViewActionButton(
                                        label = stringResource(R.string.source_webview_reload),
                                        icon = Icons.Rounded.Refresh,
                                        onClick = { onReload() },
                                    )
                                    WebViewActionButton(
                                        label = stringResource(R.string.source_webview_clear_cookies),
                                        icon = Icons.Rounded.DeleteOutline,
                                        onClick = { onClearCookies() },
                                    )
                                    WebViewActionButton(
                                        label = stringResource(R.string.source_webview_done),
                                        icon = Icons.Rounded.Check,
                                        primary = true,
                                        onClick = ::finishForRetry,
                                    )
                                }
                            } else {
                                Column(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        WbBackButton(
                                            onClick = { onBack() },
                                            size = 38.dp,
                                            background = tokens.colors.surfaceCard,
                                        )
                                        WebViewAddressBar(
                                            url = currentUrl,
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        WebViewActionButton(
                                            label = stringResource(R.string.source_webview_reload),
                                            icon = Icons.Rounded.Refresh,
                                            onClick = { onReload() },
                                            modifier = Modifier.weight(1f),
                                        )
                                        WebViewActionButton(
                                            label = stringResource(R.string.source_webview_clear_cookies),
                                            icon = Icons.Rounded.DeleteOutline,
                                            onClick = { onClearCookies() },
                                            modifier = Modifier.weight(1f),
                                        )
                                        WebViewActionButton(
                                            label = stringResource(R.string.source_webview_done),
                                            icon = Icons.Rounded.Check,
                                            primary = true,
                                            onClick = ::finishForRetry,
                                            modifier = Modifier.weight(1.15f),
                                        )
                                    }
                                }
                            }
                        }

                        val isError = error != null
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(
                                    if (isError) tokens.colors.danger.copy(alpha = 0.14f) else Color.Transparent,
                                )
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = if (isError) Icons.Rounded.ErrorOutline else Icons.Rounded.Info,
                                contentDescription = null,
                                tint = if (isError) tokens.colors.danger else tokens.colors.textMuted,
                                modifier = Modifier.size(15.dp),
                            )
                            Text(
                                text = error ?: stringResource(R.string.source_webview_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isError) tokens.colors.danger else tokens.colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(2.dp),
                        ) {
                            if (loading) {
                                LinearProgressIndicator(
                                    modifier = Modifier.fillMaxSize(),
                                    color = tokens.colors.accent,
                                    trackColor = Color.Transparent,
                                )
                            } else {
                                HorizontalDivider(
                                    thickness = 1.dp,
                                    color = tokens.colors.borderSubtle,
                                )
                            }
                        }
                    }

                    val view = webView
                    if (view != null) {
                        AndroidView(
                            factory = { view },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                        )
                    }
                }
            }
        }
    }

    private fun currentClearance(url: HttpUrl): String? =
        network.cookieJar.get(url)
            .firstOrNull { it.name == "cf_clearance" }
            ?.value
            ?.takeIf { it.isNotBlank() }

    /**
     * Automatically returns for retry once the user completes Cloudflare verification and a fresh
     * `cf_clearance` cookie is stored in the shared jar, while keeping Done / Retry as a fallback.
     */
    private fun checkVerificationCompleted(): Boolean {
        if (finished || isFinishing) return true
        val latest = targetUrl?.let(::currentClearance)
            ?: currentUrl.toHttpUrlOrNull()?.let(::currentClearance)
        if (latest == null || latest == initialClearance) {
            clearanceDetectedAtMs = 0L
            return false
        }

        val now = SystemClock.elapsedRealtime()
        if (clearanceDetectedAtMs == 0L) clearanceDetectedAtMs = now

        val title = webView?.title.orEmpty()
        val stillChallenged = CHALLENGE_TITLES.any { title.contains(it, ignoreCase = true) }
        if (stillChallenged) return false

        if (!loading || now - clearanceDetectedAtMs >= VERIFY_SETTLE_MS) {
            finishForRetry()
            return true
        }
        return false
    }

    private fun finishForRetry() {
        if (finished) return
        finished = true
        mainHandler.removeCallbacks(verificationWatcher)
        network.cookieJar.flush()
        // This means "the user returned; retry", not a claim that the site passed
        // verification. Only a successful HTTP retry can establish that.
        setResult(RESULT_OK)
        finish()
    }

    private fun finishCancelled() {
        if (finished) return
        finished = true
        mainHandler.removeCallbacks(verificationWatcher)
        network.cookieJar.flush()
        setResult(RESULT_CANCELED)
        finish()
    }

    override fun onDestroy() {
        finished = true
        mainHandler.removeCallbacks(verificationWatcher)
        webView?.let {
            (it.parent as? ViewGroup)?.removeView(it)
            it.stopLoading()
            it.destroy()
        }
        webView = null
        super.onDestroy()
    }

    companion object {
        private const val URL = "source_url"
        private const val HEADER_NAMES = "header_names"
        private const val HEADER_VALUES = "header_values"
        private const val VERIFY_POLL_INTERVAL_MS = 500L
        private const val VERIFY_SETTLE_MS = 1_200L
        private val CHALLENGE_TITLES = listOf(
            "Just a moment",
            "Attention Required",
            "Security verification",
            "Verifying you are human",
        )

        fun newIntent(context: Context, request: Request): Intent =
            Intent(context, SourceWebViewActivity::class.java).apply {
                putExtra(URL, request.cloudflareWebViewUrl().toString())
                putStringArrayListExtra(HEADER_NAMES, ArrayList(request.headers.map { it.first }))
                putStringArrayListExtra(HEADER_VALUES, ArrayList(request.headers.map { it.second }))
            }
    }
}

@Composable
private fun WebViewAddressBar(
    url: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.wb
    val parsed = url.toHttpUrlOrNull()
    val isHttps = parsed?.isHttps == true
    val display = parsed?.let { httpUrl ->
        val path = httpUrl.encodedPath.takeUnless { it == "/" }.orEmpty()
        "${httpUrl.host}$path"
    } ?: url

    Row(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(19.dp))
            .background(tokens.colors.surfaceCard)
            .border(1.dp, tokens.colors.borderSubtle, RoundedCornerShape(19.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = if (isHttps) Icons.Rounded.Lock else Icons.Rounded.Public,
            contentDescription = null,
            tint = if (isHttps) tokens.colors.success else tokens.colors.textMuted,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = display,
            style = MaterialTheme.typography.bodySmall,
            color = tokens.colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun WebViewActionButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
) {
    val tokens = MaterialTheme.wb
    val shape = RoundedCornerShape(10.dp)
    val interaction = rememberFocusInteraction()
    val fill = if (primary) tokens.colors.accent else tokens.colors.surfaceCard
    val contentColor = if (primary) tokens.colors.onAccent else tokens.colors.textPrimary

    Row(
        modifier = modifier
            .height(38.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .clip(shape)
            .background(fill)
            .then(
                if (primary) Modifier else Modifier.border(1.dp, tokens.colors.borderDefault, shape),
            )
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = if (primary) FontWeight.SemiBold else FontWeight.Medium,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
