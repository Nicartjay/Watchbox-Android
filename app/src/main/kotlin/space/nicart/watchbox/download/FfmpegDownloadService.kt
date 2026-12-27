package space.nicart.watchbox.download

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.wifi.WifiManager
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import space.nicart.watchbox.MainActivity
import space.nicart.watchbox.R
import space.nicart.watchbox.WatchBoxApplication
import space.nicart.watchbox.ui.download.formatSpeed

/**
 * Keeps in-process HLS and FFmpeg downloads alive and visible while the app is backgrounded.
 *
 * Displays live percentage, transfer speed, episode name, and queued count, opens Library →
 * Downloads when tapped, and provides Pause All and Cancel All notification actions.
 */
@UnstableApi
class FfmpegDownloadService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val controller by lazy {
        (application as WatchBoxApplication).container.downloadController
    }

    private var wakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        MediaDownloadService.ensureChannel(this)

        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                controller.pauseAll()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_CANCEL_ALL -> {
                serviceScope.launch {
                    controller.removeAll()
                }
                stopSelf()
                return START_NOT_STICKY
            }
        }

        acquireLocks()

        val notification = buildNotification(
            title = intent?.getStringExtra(EXTRA_TITLE),
            subtitle = intent?.getStringExtra(EXTRA_SUBTITLE),
            percent = intent?.getIntExtra(EXTRA_PERCENT, -1) ?: -1,
            indeterminate = intent?.getBooleanExtra(EXTRA_INDETERMINATE, true) ?: true,
            hasPausable = intent?.getBooleanExtra(EXTRA_HAS_PAUSABLE, true) ?: true,
        )

        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            } else {
                0
            },
        )

        return START_NOT_STICKY
    }

    /**
     * Android 15+ enforces a 6-hour per-24h cap on `dataSync` foreground services. Pause cleanly
     * so staged HLS segments are preserved on disk instead of crashing with RemoteServiceException.
     */
    override fun onTimeout(startId: Int, fgsType: Int) {
        controller.pauseAll()
        stopSelf()
    }

    override fun onDestroy() {
        releaseLocks()
        super.onDestroy()
    }

    private fun acquireLocks() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            val wl = wakeLock ?: pm?.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                "WatchBox:DownloadWakeLock",
            )?.apply {
                setReferenceCounted(false)
                wakeLock = this
            }
            if (wl != null && !wl.isHeld) {
                wl.acquire(WAKE_LOCK_TIMEOUT_MS)
            }
        }
        runCatching {
            val wm = applicationContext.getSystemService(WifiManager::class.java)
            val lockMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                WifiManager.WIFI_MODE_FULL_LOW_LATENCY
            } else {
                @Suppress("DEPRECATION")
                WifiManager.WIFI_MODE_FULL_HIGH_PERF
            }
            val wfl = wifiLock ?: wm?.createWifiLock(lockMode, "WatchBox:DownloadWifiLock")?.apply {
                setReferenceCounted(false)
                wifiLock = this
            }
            if (wfl != null && !wfl.isHeld) {
                wfl.acquire()
            }
        }
    }

    private fun releaseLocks() {
        runCatching {
            wakeLock?.let { if (it.isHeld) it.release() }
            wakeLock = null
        }
        runCatching {
            wifiLock?.let { if (it.isHeld) it.release() }
            wifiLock = null
        }
    }

    private fun buildNotification(
        title: String?,
        subtitle: String?,
        percent: Int,
        indeterminate: Boolean,
        hasPausable: Boolean,
    ): Notification {
        val openIntent = MainActivity.openDownloadsIntent(this)
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_OPEN_DOWNLOADS,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, MediaDownloadService.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download_notification)
            .setContentTitle(title?.takeIf { it.isNotBlank() } ?: getString(R.string.download_notification_title))
            .setContentText(subtitle?.takeIf { it.isNotBlank() } ?: getString(R.string.download_notification_generic))
            .setContentIntent(contentPendingIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)

        if (indeterminate || percent < 0) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, percent.coerceIn(0, 100), false)
        }

        if (hasPausable) {
            val pauseIntent = Intent(this, FfmpegDownloadService::class.java).setAction(ACTION_PAUSE_ALL)
            val pausePending = PendingIntent.getService(
                this,
                REQUEST_PAUSE_ALL,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, getString(R.string.downloads_pause_all), pausePending)
        }

        val cancelIntent = Intent(this, FfmpegDownloadService::class.java).setAction(ACTION_CANCEL_ALL)
        val cancelPending = PendingIntent.getService(
            this,
            REQUEST_CANCEL_ALL,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(0, getString(R.string.download_cancel_confirm), cancelPending)

        return builder.build()
    }

    companion object {
        private const val NOTIFICATION_ID = 4_101
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_SUBTITLE = "subtitle"
        private const val EXTRA_PERCENT = "percent"
        private const val EXTRA_INDETERMINATE = "indeterminate"
        private const val EXTRA_HAS_PAUSABLE = "has_pausable"
        private const val ACTION_PAUSE_ALL = "space.nicart.watchbox.download.ACTION_PAUSE_ALL"
        private const val ACTION_CANCEL_ALL = "space.nicart.watchbox.download.ACTION_CANCEL_ALL"
        private const val REQUEST_OPEN_DOWNLOADS = 4_200
        private const val REQUEST_PAUSE_ALL = 4_201
        private const val REQUEST_CANCEL_ALL = 4_202
        private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60L * 60L * 1_000L

        fun start(context: Context, title: String) {
            val intent = Intent(context, FfmpegDownloadService::class.java)
                .putExtra(EXTRA_TITLE, title)
            runCatching {
                androidx.core.content.ContextCompat.startForegroundService(context, intent)
            }
        }

        /** Updates the live foreground notification with current progress, speed, and queue count. */
        fun updateNotification(
            context: Context,
            snapshot: DownloadController.ActiveNotificationSnapshot,
        ) {
            val title = buildString {
                append(snapshot.primaryTitle)
                if (snapshot.primaryEpisode.isNotBlank()) {
                    append(" · ")
                    append(snapshot.primaryEpisode)
                }
            }
            val details = buildList {
                if (!snapshot.indeterminate) add("${snapshot.percent}%")
                if (snapshot.bytesPerSecond > 0L) add(formatSpeed(snapshot.bytesPerSecond))
                val extraActive = (snapshot.activeCount - 1).coerceAtLeast(0)
                val others = extraActive + snapshot.queuedCount
                if (others > 0) add("+$others in queue")
            }.joinToString(" · ")

            val openIntent = MainActivity.openDownloadsIntent(context)
            val contentPendingIntent = PendingIntent.getActivity(
                context,
                REQUEST_OPEN_DOWNLOADS,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

            val builder = NotificationCompat.Builder(context, MediaDownloadService.CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_download_notification)
                .setContentTitle(title)
                .setContentText(details.ifBlank { context.getString(R.string.download_notification_title) })
                .setContentIntent(contentPendingIntent)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)

            if (snapshot.indeterminate) {
                builder.setProgress(0, 0, true)
            } else {
                builder.setProgress(100, snapshot.percent.coerceIn(0, 100), false)
            }

            if (snapshot.hasPausable) {
                val pauseIntent = Intent(context, FfmpegDownloadService::class.java).setAction(ACTION_PAUSE_ALL)
                val pausePending = PendingIntent.getService(
                    context,
                    REQUEST_PAUSE_ALL,
                    pauseIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(0, context.getString(R.string.downloads_pause_all), pausePending)
            }

            val cancelIntent = Intent(context, FfmpegDownloadService::class.java).setAction(ACTION_CANCEL_ALL)
            val cancelPending = PendingIntent.getService(
                context,
                REQUEST_CANCEL_ALL,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.addAction(0, context.getString(R.string.download_cancel_confirm), cancelPending)

            runCatching {
                val nm = context.getSystemService(NotificationManager::class.java)
                nm?.notify(NOTIFICATION_ID, builder.build())
            }
        }

        fun stop(context: Context) {
            runCatching {
                context.stopService(Intent(context, FfmpegDownloadService::class.java))
            }
        }
    }
}
