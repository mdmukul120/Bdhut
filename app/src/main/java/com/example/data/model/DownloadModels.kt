package com.example.data.model

enum class DownloadStatus {
    QUEUED,
    DOWNLOADING,
    PAUSED,
    COMPLETED,
    FAILED
}

enum class DownloadMediaType {
    MUSIC,
    VIDEO
}

data class OfflineDownloadItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val posterUrl: String?,
    val providerId: String,
    val quality: String,
    val serverName: String,
    val remoteUrl: String,
    val localFilePath: String,
    val mimeExt: String,
    val mediaType: DownloadMediaType = DownloadMediaType.MUSIC,
    val statusNote: String? = null,
    val downloadedBytes: Long = 0L,
    val totalBytes: Long = -1L,
    val speedBytesPerSec: Long = 0L,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val errorMessage: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val completedAtMillis: Long? = null
) {
    val progressFraction: Float
        get() = when {
            status == DownloadStatus.COMPLETED -> 1f
            totalBytes > 0L -> (downloadedBytes.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }

    val progressPercent: Int
        get() = (progressFraction * 100f).toInt().coerceIn(0, 100)
}
