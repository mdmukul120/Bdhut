package com.example.ui.download

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.download.OfflineDownloadManager
import com.example.data.model.OfflineDownloadItem

class MovieDownloadService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_ALL -> {
                OfflineDownloadManager.getInstance(applicationContext).pauseAllActive()
                stopSelfCleanly()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_ONE -> {
                val id = intent.getStringExtra(EXTRA_DOWNLOAD_ID).orEmpty()
                if (id.isNotBlank()) {
                    OfflineDownloadManager.getInstance(applicationContext).pauseDownload(id)
                }
                return START_NOT_STICKY
            }
            ACTION_STOP -> {
                stopSelfCleanly()
                return START_NOT_STICKY
            }
        }

        val downloadId = intent?.getStringExtra(EXTRA_DOWNLOAD_ID).orEmpty()
        val title = intent?.getStringExtra(EXTRA_TITLE)?.ifBlank { null } ?: "Downloading Music"
        val quality = intent?.getStringExtra(EXTRA_QUALITY)?.ifBlank { null } ?: "320 kbps"
        val percent = intent?.getIntExtra(EXTRA_PERCENT, 0)?.coerceIn(0, 100) ?: 0
        val indeterminate = intent?.getBooleanExtra(EXTRA_INDETERMINATE, true) ?: true
        val downloadedBytes = intent?.getLongExtra(EXTRA_DOWNLOADED_BYTES, 0L) ?: 0L
        val totalBytes = intent?.getLongExtra(EXTRA_TOTAL_BYTES, -1L) ?: -1L
        val speedBps = intent?.getLongExtra(EXTRA_SPEED_BPS, 0L) ?: 0L
        val activeCount = intent?.getIntExtra(EXTRA_ACTIVE_COUNT, 1) ?: 1

        ensureChannels(this)
        val statusNote = intent?.getStringExtra(EXTRA_STATUS_NOTE)?.takeIf { it.isNotBlank() }
        val notification = buildNotification(
            context = this,
            downloadId = downloadId,
            title = title,
            quality = quality,
            statusNote = statusNote,
            percent = percent,
            indeterminate = indeterminate,
            downloadedBytes = downloadedBytes,
            totalBytes = totalBytes,
            speedBps = speedBps,
            activeCount = activeCount
        )

        val started = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID_PROGRESS,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID_PROGRESS, notification)
            }
        }.isSuccess

        if (!started) {
            isServiceForeground = false
            stopSelf()
            return START_NOT_STICKY
        }
        isServiceForeground = true
        return START_NOT_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        stopSelfCleanly()
    }

    override fun onDestroy() {
        isServiceForeground = false
        super.onDestroy()
    }

    private fun stopSelfCleanly() {
        isServiceForeground = false
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        }
        runCatching {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(NOTIFICATION_ID_PROGRESS)
        }
        runCatching { stopSelf() }
    }

    companion object {
        const val CHANNEL_PROGRESS_ID = "cricplay_movie_downloads_progress"
        const val CHANNEL_COMPLETE_ID = "cricplay_movie_downloads_complete"
        private const val NOTIFICATION_ID_PROGRESS = 3042
        const val EXTRA_OPEN_DOWNLOADS_TAB = "open_downloads_tab"

        private const val EXTRA_DOWNLOAD_ID = "extra_download_id"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_QUALITY = "extra_quality"
        private const val EXTRA_PERCENT = "extra_percent"
        private const val EXTRA_INDETERMINATE = "extra_indeterminate"
        private const val EXTRA_DOWNLOADED_BYTES = "extra_downloaded_bytes"
        private const val EXTRA_TOTAL_BYTES = "extra_total_bytes"
        private const val EXTRA_SPEED_BPS = "extra_speed_bps"
        private const val EXTRA_ACTIVE_COUNT = "extra_active_count"
        private const val EXTRA_STATUS_NOTE = "extra_status_note"

        private const val ACTION_PAUSE_ALL = "com.example.action.PAUSE_ALL_DOWNLOADS"
        private const val ACTION_PAUSE_ONE = "com.example.action.PAUSE_ONE_DOWNLOAD"
        private const val ACTION_STOP = "com.example.action.STOP_DOWNLOAD_SERVICE"

        @Volatile
        private var isServiceForeground = false

        @Volatile
        private var lastNotifyUpdateMs = 0L

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (manager.getNotificationChannel(CHANNEL_PROGRESS_ID) == null) {
                    val progressChannel = NotificationChannel(
                        CHANNEL_PROGRESS_ID,
                        context.getString(R.string.download_notification_channel_name),
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Live music download progress and speed"
                        setShowBadge(false)
                    }
                    manager.createNotificationChannel(progressChannel)
                }
                if (manager.getNotificationChannel(CHANNEL_COMPLETE_ID) == null) {
                    val completeChannel = NotificationChannel(
                        CHANNEL_COMPLETE_ID,
                        "Completed Offline Music",
                        NotificationManager.IMPORTANCE_DEFAULT
                    ).apply {
                        description = "Alerts when an offline music download finishes"
                    }
                    manager.createNotificationChannel(completeChannel)
                }
            }
        }

        private fun buildNotification(
            context: Context,
            downloadId: String,
            title: String,
            quality: String,
            statusNote: String?,
            percent: Int,
            indeterminate: Boolean,
            downloadedBytes: Long,
            totalBytes: Long,
            speedBps: Long,
            activeCount: Int
        ): Notification {
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_OPEN_DOWNLOADS_TAB, true)
            }
            val openPending = PendingIntent.getActivity(
                context,
                301,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val pauseIntent = Intent(context, MovieDownloadService::class.java).apply {
                action = if (downloadId.isNotBlank() && activeCount <= 1) ACTION_PAUSE_ONE else ACTION_PAUSE_ALL
                putExtra(EXTRA_DOWNLOAD_ID, downloadId)
            }
            val pausePending = PendingIntent.getService(
                context,
                302,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val sizeText = if (totalBytes > 0L) {
                "${OfflineDownloadManager.formatBytes(downloadedBytes)} / ${OfflineDownloadManager.formatBytes(totalBytes)}"
            } else {
                OfflineDownloadManager.formatBytes(downloadedBytes)
            }
            val speedText = if (speedBps > 0L) " • ${OfflineDownloadManager.formatSpeed(speedBps)}" else ""
            val queueSuffix = if (activeCount > 1) " (+${activeCount - 1} queued)" else ""
            val statusLine = when {
                !statusNote.isNullOrBlank() && totalBytes <= 0L -> "$quality • $statusNote$queueSuffix"
                indeterminate -> "$quality • Connecting…$queueSuffix"
                else -> "$quality • $percent% • $sizeText$speedText$queueSuffix"
            }

            return NotificationCompat.Builder(context, CHANNEL_PROGRESS_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(statusLine)
                .setSubText("Offline Download")
                .setProgress(100, percent, indeterminate)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(openPending)
                .addAction(
                    android.R.drawable.ic_media_pause,
                    "Pause",
                    pausePending
                )
                .build()
        }

        fun startOrUpdateProgress(
            context: Context,
            primaryItem: OfflineDownloadItem,
            activeCount: Int
        ) {
            runCatching {
                ensureChannels(context)
                val now = System.currentTimeMillis()
                if (isServiceForeground) {
                    if (now - lastNotifyUpdateMs < 500L) return
                    lastNotifyUpdateMs = now
                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val notification = buildNotification(
                        context = context,
                        downloadId = primaryItem.id,
                        title = primaryItem.title,
                        quality = primaryItem.quality,
                        statusNote = primaryItem.statusNote,
                        percent = primaryItem.progressPercent,
                        indeterminate = primaryItem.totalBytes <= 0L,
                        downloadedBytes = primaryItem.downloadedBytes,
                        totalBytes = primaryItem.totalBytes,
                        speedBps = primaryItem.speedBytesPerSec,
                        activeCount = activeCount
                    )
                    manager.notify(NOTIFICATION_ID_PROGRESS, notification)
                    return
                }

                lastNotifyUpdateMs = now
                val intent = Intent(context, MovieDownloadService::class.java).apply {
                    putExtra(EXTRA_DOWNLOAD_ID, primaryItem.id)
                    putExtra(EXTRA_TITLE, primaryItem.title)
                    putExtra(EXTRA_QUALITY, primaryItem.quality)
                    putExtra(EXTRA_STATUS_NOTE, primaryItem.statusNote.orEmpty())
                    putExtra(EXTRA_PERCENT, primaryItem.progressPercent)
                    putExtra(EXTRA_INDETERMINATE, primaryItem.totalBytes <= 0L)
                    putExtra(EXTRA_DOWNLOADED_BYTES, primaryItem.downloadedBytes)
                    putExtra(EXTRA_TOTAL_BYTES, primaryItem.totalBytes)
                    putExtra(EXTRA_SPEED_BPS, primaryItem.speedBytesPerSec)
                    putExtra(EXTRA_ACTIVE_COUNT, activeCount)
                }
                val startedService = runCatching {
                    ContextCompat.startForegroundService(context, intent)
                }.isSuccess
                if (!startedService) {
                    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    val notification = buildNotification(
                        context = context,
                        downloadId = primaryItem.id,
                        title = primaryItem.title,
                        quality = primaryItem.quality,
                        statusNote = primaryItem.statusNote,
                        percent = primaryItem.progressPercent,
                        indeterminate = primaryItem.totalBytes <= 0L,
                        downloadedBytes = primaryItem.downloadedBytes,
                        totalBytes = primaryItem.totalBytes,
                        speedBps = primaryItem.speedBytesPerSec,
                        activeCount = activeCount
                    )
                    manager.notify(NOTIFICATION_ID_PROGRESS, notification)
                }
            }
        }

        fun stopProgress(context: Context) {
            isServiceForeground = false
            runCatching {
                context.stopService(Intent(context, MovieDownloadService::class.java))
            }
            runCatching {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.cancel(NOTIFICATION_ID_PROGRESS)
            }
        }

        fun notifyCompleted(context: Context, item: OfflineDownloadItem) {
            runCatching {
                ensureChannels(context)
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val openIntent = Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_OPEN_DOWNLOADS_TAB, true)
                }
                val openPending = PendingIntent.getActivity(
                    context,
                    item.id.hashCode(),
                    openIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
                val sizeLabel = OfflineDownloadManager.formatBytes(item.downloadedBytes)
                val notification = NotificationCompat.Builder(context, CHANNEL_COMPLETE_ID)
                    .setSmallIcon(android.R.drawable.stat_sys_download_done)
                    .setContentTitle("${item.title} (${item.quality})")
                    .setContentText("Download complete • $sizeLabel • Tap to open Downloads")
                    .setAutoCancel(true)
                    .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                    .setContentIntent(openPending)
                    .build()

                manager.notify(3500 + (item.id.hashCode() and 0x0FFF), notification)
            }
        }
    }
}
