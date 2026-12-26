package space.nicart.watchbox.ui.webview

import space.nicart.watchbox.core.ui.WbTokens
import space.nicart.watchbox.core.ui.cinemaPressScale

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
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
import androidx.compose.foundation.Canvas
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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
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
import space.nicart.watchbox.BuildConfig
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

    private val isTvFormFactor = BuildConfig.FORM_FACTOR == "tv"
    private var cursorMode by mutableStateOf(BuildConfig.FORM_FACTOR == "tv")
    private var cursorX by mutableFloatStateOf(-1f)
    private var cursorY by mutableFloatStateOf(-1f)
    private var cursorPressed by mutableStateOf(false)
    private var webViewWidthPx = 0
    private var webViewHeightPx = 0
    private var touchDownTimeMs = 0L
    private var toolbarFocusRequester: FocusRequester? = null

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
                val doneFocusRequester = remember { FocusRequester() }
                toolbarFocusRequester = doneFocusRequester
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
                                        modifier = Modifier.focusRequester(doneFocusRequester),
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
                                text = error ?: stringResource(
                                    if (isTvFormFactor) R.string.source_webview_tv_hint else R.string.source_webview_hint,
                                ),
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
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .onSizeChanged { size ->
                                    webViewWidthPx = size.width
                                    webViewHeightPx = size.height
                                    if (size.width > 0 && size.height > 0) {
                                        if (cursorX < 0f || cursorY < 0f) {
                                            cursorX = size.width * 0.5f
                                            cursorY = size.height * 0.42f
                                        } else {
                                            cursorX = cursorX.coerceIn(0f, (size.width - 1).toFloat())
                                            cursorY = cursorY.coerceIn(0f, (size.height - 1).toFloat())
                                        }
                                    }
                                },
                        ) {
                            AndroidView(
                                factory = { view },
                                modifier = Modifier.fillMaxSize(),
                            )
                            if (isTvFormFactor && cursorMode && cursorX >= 0f && cursorY >= 0f) {
                                WebViewCursorOverlay(
                                    x = cursorX,
                                    y = cursorY,
                                    pressed = cursorPressed,
                                    accent = tokens.colors.accent,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Overriding ComponentActivity's restricted dispatchKeyEvent is the supported way to
    // intercept TV remote keys before the Compose content sees them.
    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val view = webView
        if (!isTvFormFactor || view == null || webViewWidthPx <= 0 || webViewHeightPx <= 0) {
            return super.dispatchKeyEvent(event)
        }

        val keyCode = event.keyCode
        val action = event.action

        if (!cursorMode) {
            if (keyCode == KeyEvent.KEYCODE_DPAD_DOWN && action == KeyEvent.ACTION_DOWN) {
                cursorMode = true
                currentFocus?.clearFocus()
                cursorY = cursorY.coerceAtLeast(24f * resources.displayMetrics.density)
                return true
            }
            return super.dispatchKeyEvent(event)
        }

        val density = resources.displayMetrics.density
        val maxX = (webViewWidthPx - 1).coerceAtLeast(0).toFloat()
        val maxY = (webViewHeightPx - 1).coerceAtLeast(0).toFloat()
        val step = (14f + event.repeatCount.coerceAtMost(12) * 3.5f) * density

        return when (keyCode) {
            KeyEvent.KEYCODE_DPAD_UP -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (cursorY <= 1f) {
                        if (view.canScrollVertically(-1)) {
                            view.scrollBy(0, -step.toInt().coerceAtLeast(1))
                        } else if (event.repeatCount == 0) {
                            cursorMode = false
                            cursorPressed = false
                            toolbarFocusRequester?.requestFocus()
                        }
                    } else {
                        cursorY = (cursorY - step).coerceAtLeast(0f)
                    }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_DOWN -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    if (cursorY >= maxY - 1f && view.canScrollVertically(1)) {
                        view.scrollBy(0, step.toInt().coerceAtLeast(1))
                    } else {
                        cursorY = (cursorY + step).coerceAtMost(maxY)
                    }
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_LEFT -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    cursorX = (cursorX - step).coerceAtLeast(0f)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_RIGHT -> {
                if (action == KeyEvent.ACTION_DOWN) {
                    cursorX = (cursorX + step).coerceAtMost(maxX)
                }
                true
            }
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            -> {
                if (action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
                    cursorPressed = true
                    touchDownTimeMs = SystemClock.uptimeMillis()
                    dispatchWebViewTouch(view, MotionEvent.ACTION_DOWN, touchDownTimeMs, touchDownTimeMs)
                } else if (action == KeyEvent.ACTION_UP) {
                    cursorPressed = false
                    val upTime = SystemClock.uptimeMillis()
                    val downTime = if (touchDownTimeMs > 0L) touchDownTimeMs else upTime
                    dispatchWebViewTouch(view, MotionEvent.ACTION_UP, downTime, upTime)
                    touchDownTimeMs = 0L
                }
                true
            }
            else -> super.dispatchKeyEvent(event)
        }
    }

    private fun dispatchWebViewTouch(view: WebView, action: Int, downTime: Long, eventTime: Long) {
        val motion = MotionEvent.obtain(downTime, eventTime, action, cursorX, cursorY, 0)
        motion.source = InputDevice.SOURCE_TOUCHSCREEN
        try {
            view.dispatchTouchEvent(motion)
        } finally {
            motion.recycle()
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
            .height(40.dp)
            .clip(RoundedCornerShape(WbTokens.Radius.glassCapsule))
            .background(tokens.colors.surfaceContainerHigh)
            .padding(horizontal = 14.dp),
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
    val shape = RoundedCornerShape(WbTokens.Radius.glassCapsule)
    val interaction = rememberFocusInteraction()
    val fill = if (primary) tokens.colors.heroPrimaryCta else tokens.colors.surfaceContainerHigh
    val contentColor = if (primary) tokens.colors.heroOnPrimaryCta else tokens.colors.textPrimary

    Row(
        modifier = modifier
            .height(40.dp)
            .adaptiveFocus(interaction, shape, scale = false)
            .cinemaPressScale(interaction)
            .clip(shape)
            .background(fill)
            .clickable(
                interactionSource = interaction,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(horizontal = 16.dp),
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

@Composable
private fun WebViewCursorOverlay(
    x: Float,
    y: Float,
    pressed: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val s = 1.dp.toPx()
        if (pressed) {
            drawCircle(
                color = accent.copy(alpha = 0.32f),
                radius = 16f * s,
                center = Offset(x, y),
            )
            drawCircle(
                color = accent,
                radius = 16f * s,
                center = Offset(x, y),
                style = Stroke(width = 2f * s),
            )
        }

        val pointer = Path().apply {
            moveTo(x, y)
            lineTo(x, y + 22f * s)
            lineTo(x + 5.5f * s, y + 17f * s)
            lineTo(x + 10f * s, y + 25f * s)
            lineTo(x + 13.5f * s, y + 23.2f * s)
            lineTo(x + 9f * s, y + 15.2f * s)
            lineTo(x + 15.5f * s, y + 15.2f * s)
            close()
        }

        val shadow = Path().apply {
            moveTo(x + 1.5f * s, y + 2f * s)
            lineTo(x + 1.5f * s, y + 24f * s)
            lineTo(x + 7f * s, y + 19f * s)
            lineTo(x + 11.5f * s, y + 27f * s)
            lineTo(x + 15f * s, y + 25.2f * s)
            lineTo(x + 10.5f * s, y + 17.2f * s)
            lineTo(x + 17f * s, y + 17.2f * s)
            close()
        }

        drawPath(shadow, color = Color.Black.copy(alpha = 0.35f))
        drawPath(
            pointer,
            color = Color.Black,
            style = Stroke(
                width = 3.2f * s,
                join = StrokeJoin.Round,
                cap = StrokeCap.Round,
            ),
        )
        drawPath(pointer, color = if (pressed) accent else Color.White)
    }
}
