package com.example.data.download

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.model.DownloadMediaType
import com.example.data.model.DownloadStatus
import com.example.data.model.MusicTrack
import com.example.data.model.OfflineDownloadItem
import com.example.data.network.HttpClientProvider
import com.example.data.youtube.SsFormatOption
import com.example.data.youtube.SsYouTubeDownloadRepository
import com.example.data.youtube.YtVideoItem
import com.example.ui.download.MovieDownloadService
import com.example.security.EndpointVault
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class OfflineDownloadManager private constructor(context: Context) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val metadataFile: File
        get() = File(appContext.filesDir, METADATA_FILE_NAME)

    private val musicDownloadDir: File
        get() {
            val base = appContext.getExternalFilesDir(Environment.DIRECTORY_MUSIC)
                ?: appContext.filesDir
            return File(base, "offline_music").apply {
                if (!exists()) mkdirs()
            }
        }

    private val videoDownloadDir: File
        get() {
            val base = appContext.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: appContext.filesDir
            return File(base, "offline_youtube_videos").apply {
                if (!exists()) mkdirs()
            }
        }

    private val downloadClient: OkHttpClient by lazy {
        HttpClientProvider.client.newBuilder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .callTimeout(0, TimeUnit.MILLISECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    private val http1DownloadClient: OkHttpClient by lazy {
        downloadClient.newBuilder()
            .protocols(listOf(Protocol.HTTP_1_1))
            .build()
    }

    private val activeJobs = ConcurrentHashMap<String, Job>()
    private val listLock = Any()

    private val _downloads = MutableStateFlow<List<OfflineDownloadItem>>(emptyList())
    val downloads: StateFlow<List<OfflineDownloadItem>> = _downloads.asStateFlow()

    init {
        val loaded = loadMetadataFromDisk()
            .filter { isPlayableAudioFile(it) || isPlayableVideoFile(it) }
            .map { item ->
                val partFile = File("${item.localFilePath}.part")
                val finalFile = File(item.localFilePath)
                when {
                    item.status == DownloadStatus.COMPLETED && finalFile.exists() -> item
                    item.status == DownloadStatus.COMPLETED && !finalFile.exists() -> {
                        item.copy(status = DownloadStatus.FAILED, errorMessage = "Offline file missing", speedBytesPerSec = 0L)
                    }
                    item.status == DownloadStatus.DOWNLOADING || item.status == DownloadStatus.QUEUED -> {
                        val savedBytes = if (partFile.exists()) partFile.length() else item.downloadedBytes
                        item.copy(
                            status = DownloadStatus.PAUSED,
                            downloadedBytes = savedBytes,
                            statusNote = null,
                            speedBytesPerSec = 0L
                        )
                    }
                    else -> item.copy(speedBytesPerSec = 0L, statusNote = null)
                }
            }
        _downloads.value = loaded
        persistMetadata(loaded)
    }

    fun enqueueMusicDownload(track: MusicTrack): OfflineDownloadItem {
        val cleanUrl = track.audioUrl.trim()
        val existing = _downloads.value.firstOrNull {
            it.mediaType == DownloadMediaType.MUSIC &&
                it.remoteUrl.equals(cleanUrl, ignoreCase = true) &&
                it.title.equals(track.title.trim(), ignoreCase = true)
        }
        if (existing != null) {
            val fileExists = File(existing.localFilePath).exists()
            when {
                existing.status == DownloadStatus.COMPLETED && fileExists -> return existing
                existing.status == DownloadStatus.DOWNLOADING || existing.status == DownloadStatus.QUEUED -> return existing
                else -> {
                    if (existing.status == DownloadStatus.COMPLETED && !fileExists) {
                        updateItem(existing.id) {
                            it.copy(
                                status = DownloadStatus.QUEUED,
                                downloadedBytes = 0L,
                                errorMessage = null,
                                statusNote = null,
                                speedBytesPerSec = 0L
                            )
                        }
                        startWorker(existing.id)
                    } else {
                        resumeDownload(existing.id)
                    }
                    return existing
                }
            }
        }

        val id = UUID.randomUUID().toString()
        val ext = normalizeExt("", cleanUrl)
        val safeName = sanitizeFileName("${track.title}_320kbps_${id.take(6)}", ext)
        val destFile = File(musicDownloadDir, safeName)
        val subtitle = listOf(track.artist, track.album)
            .filter { it.isNotBlank() }
            .joinToString(" • ")
            .ifBlank { "Music Track" }

        val item = OfflineDownloadItem(
            id = id,
            title = track.title.trim().ifBlank { "Song" },
            subtitle = subtitle,
            posterUrl = track.imageUrl,
            providerId = "music",
            quality = "320 kbps",
            serverName = "CricPlay Music",
            remoteUrl = cleanUrl,
            localFilePath = destFile.absolutePath,
            mimeExt = ext,
            mediaType = DownloadMediaType.MUSIC,
            status = DownloadStatus.QUEUED
        )

        synchronized(listLock) {
            val updated = listOf(item) + _downloads.value
            _downloads.value = updated
            persistMetadata(updated)
        }
        startWorker(item.id)
        return item
    }

    fun enqueueYouTubeDownload(
        video: YtVideoItem,
        resolvedTitle: String,
        thumbUrl: String?,
        format: SsFormatOption
    ): OfflineDownloadItem {
        val mediaType = if (format.isAudio) DownloadMediaType.MUSIC else DownloadMediaType.VIDEO
        val ext = format.ext.trim().lowercase(Locale.US).ifBlank {
            if (format.isAudio) "mp3" else "mp4"
        }
        val providerId = if (format.isAudio) "youtube_audio" else "youtube_video"
        val serverName = if (format.isConverterUI) "SSYouTube Convert" else "SSYouTube Direct"
        val cleanTitle = resolvedTitle.trim().ifBlank { video.title.ifBlank { "YouTube Video" } }

        val existing = _downloads.value.firstOrNull {
            it.mediaType == mediaType &&
                it.title.equals(cleanTitle, ignoreCase = true) &&
                it.quality.equals(format.label, ignoreCase = true) &&
                it.providerId.startsWith("youtube", ignoreCase = true)
        }
        if (existing != null) {
            val fileExists = File(existing.localFilePath).exists()
            when {
                existing.status == DownloadStatus.COMPLETED && fileExists -> return existing
                existing.status == DownloadStatus.DOWNLOADING || existing.status == DownloadStatus.QUEUED -> return existing
                else -> {
                    activeJobs.remove(existing.id)?.cancel()
                    runCatching { File("${existing.localFilePath}.part").delete() }
                    updateItem(existing.id) {
                        it.copy(
                            remoteUrl = format.url,
                            serverName = serverName,
                            posterUrl = thumbUrl ?: video.thumb,
                            totalBytes = format.fileSizeBytes.takeIf { s -> s > 0L } ?: -1L,
                            downloadedBytes = 0L,
                            status = DownloadStatus.QUEUED,
                            statusNote = if (format.isConverterUI) "Preparing converter…" else "Connecting…",
                            errorMessage = null,
                            speedBytesPerSec = 0L
                        )
                    }
                    startWorker(existing.id)
                    return _downloads.value.firstOrNull { it.id == existing.id } ?: existing
                }
            }
        }

        val id = UUID.randomUUID().toString()
        val qualSlug = format.quality.replace(Regex("[^a-zA-Z0-9]"), "")
            .ifBlank { if (format.isAudio) "audio" else "video" }
        val safeName = sanitizeFileName("${cleanTitle}_${qualSlug}_${id.take(6)}", ext)
        val destDir = if (mediaType == DownloadMediaType.VIDEO) videoDownloadDir else musicDownloadDir
        val destFile = File(destDir, safeName)
        val subtitle = video.channel.trim().ifBlank { "YouTube" }

        val item = OfflineDownloadItem(
            id = id,
            title = cleanTitle,
            subtitle = subtitle,
            posterUrl = thumbUrl?.takeIf { it.isNotBlank() } ?: video.thumb,
            providerId = providerId,
            quality = format.label,
            serverName = serverName,
            remoteUrl = format.url,
            localFilePath = destFile.absolutePath,
            mimeExt = ext,
            mediaType = mediaType,
            statusNote = if (format.isConverterUI) "Preparing converter…" else null,
            totalBytes = format.fileSizeBytes.takeIf { it > 0L } ?: -1L,
            status = DownloadStatus.QUEUED
        )

        synchronized(listLock) {
            val updated = listOf(item) + _downloads.value
            _downloads.value = updated
            persistMetadata(updated)
        }
        startWorker(item.id)
        return item
    }

    fun pauseDownload(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        updateItem(downloadId) { current ->
            if (current.status == DownloadStatus.COMPLETED) current
            else current.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, statusNote = null)
        }
        syncNotification()
    }

    fun resumeDownload(downloadId: String) {
        val current = _downloads.value.firstOrNull { it.id == downloadId } ?: return
        if (current.status == DownloadStatus.COMPLETED && File(current.localFilePath).exists()) return
        if (current.status == DownloadStatus.DOWNLOADING && activeJobs.containsKey(downloadId)) return
        updateItem(downloadId) {
            it.copy(status = DownloadStatus.QUEUED, errorMessage = null, speedBytesPerSec = 0L)
        }
        startWorker(downloadId)
    }

    fun pauseAllActive() {
        val ids = _downloads.value
            .filter { it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED }
            .map { it.id }
        ids.forEach { id ->
            activeJobs.remove(id)?.cancel()
            updateItem(id) { it.copy(status = DownloadStatus.PAUSED, speedBytesPerSec = 0L, statusNote = null) }
        }
        syncNotification()
    }

    fun deleteDownload(downloadId: String) {
        activeJobs.remove(downloadId)?.cancel()
        val target = _downloads.value.firstOrNull { it.id == downloadId }
        synchronized(listLock) {
            val updated = _downloads.value.filterNot { it.id == downloadId }
            _downloads.value = updated
            persistMetadata(updated)
        }
        if (target != null) {
            runCatching { File(target.localFilePath).delete() }
            runCatching { File("${target.localFilePath}.part").delete() }
        }
        syncNotification()
    }

    fun getPlayableLocalUri(item: OfflineDownloadItem): String? {
        if (item.status != DownloadStatus.COMPLETED) return null
        if (!isPlayableAudioFile(item) && !isPlayableVideoFile(item)) return null
        val file = File(item.localFilePath)
        if (!file.exists() || file.length() <= 0L) return null
        return Uri.fromFile(file).toString()
    }

    private fun startWorker(downloadId: String) {
        if (activeJobs.containsKey(downloadId)) return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            executeDownload(downloadId)
        }
        val existing = activeJobs.putIfAbsent(downloadId, job)
        if (existing == null) {
            job.start()
            syncNotification()
        } else {
            job.cancel()
        }
    }

    private fun openDownloadResponseWithFallback(
        url: String,
        existingBytes: Long
    ): Pair<Response, Boolean> {
        fun buildReq(targetUrl: String, rangeStart: Long): Request {
            val referer = when {
                targetUrl.contains(EndpointVault.ssyt_conv_host(), ignoreCase = true) -> EndpointVault.ssyt_conv_ref()
                targetUrl.contains("googlevideo.com", ignoreCase = true) -> null
                else -> runCatching {
                    val u = URI(targetUrl)
                    "${u.scheme}://${u.authority}/"
                }.getOrNull()
            }
            return Request.Builder()
                .url(targetUrl)
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Accept", "*/*")
                .header("Accept-Encoding", "identity")
                .apply {
                    if (!referer.isNullOrBlank()) {
                        header("Referer", referer)
                    }
                    if (rangeStart > 0L) {
                        header("Range", "bytes=$rangeStart-")
                    }
                }
                .build()
        }

        val initialReq = buildReq(url, existingBytes)
        val response = try {
            downloadClient.newCall(initialReq).execute()
        } catch (_: IOException) {
            http1DownloadClient.newCall(initialReq).execute()
        }

        if (existingBytes > 0L && response.code in listOf(400, 403, 416, 501)) {
            response.close()
            val freshReq = buildReq(url, 0L)
            val freshResp = try {
                downloadClient.newCall(freshReq).execute()
            } catch (_: IOException) {
                http1DownloadClient.newCall(freshReq).execute()
            }
            if (freshResp.isSuccessful || freshResp.code !in listOf(401, 403, 500, 502, 503)) {
                return freshResp to true
            }
            freshResp.close()
        }

        if (!response.isSuccessful && response.code in listOf(401, 403, 500, 502, 503)) {
            response.close()
            val cleanNoRefReq = Request.Builder()
                .url(url)
                .header("User-Agent", HttpClientProvider.DEFAULT_USER_AGENT)
                .header("Accept", "*/*")
                .build()
            val cleanResp = try {
                downloadClient.newCall(cleanNoRefReq).execute()
            } catch (_: IOException) {
                http1DownloadClient.newCall(cleanNoRefReq).execute()
            }
            return cleanResp to (existingBytes > 0L)
        }

        return response to false
    }

    private suspend fun executeDownload(downloadId: String) {
        var finishedItem: OfflineDownloadItem? = null
        try {
            var item = _downloads.value.firstOrNull { it.id == downloadId } ?: return
            val finalFile = File(item.localFilePath)
            val partFile = File("${item.localFilePath}.part")
            finalFile.parentFile?.mkdirs()

            var existingBytes = if (partFile.exists()) partFile.length() else 0L
            updateItem(downloadId) {
                it.copy(
                    status = DownloadStatus.DOWNLOADING,
                    downloadedBytes = existingBytes,
                    errorMessage = null
                )
            }
            syncNotification()

            var effectiveUrl = item.remoteUrl.trim()
            if (item.serverName.equals("SSYouTube Convert", ignoreCase = true) &&
                effectiveUrl.contains(EndpointVault.ssyt_conv_path(), ignoreCase = true)
            ) {
                updateItem(downloadId) {
                    it.copy(
                        status = DownloadStatus.DOWNLOADING,
                        statusNote = "Preparing converter…"
                    )
                }
                syncNotification()
                effectiveUrl = SsYouTubeDownloadRepository.resolveConverterUiDownloadUrl(effectiveUrl) { pct, step ->
                    updateItem(downloadId) {
                        it.copy(
                            status = DownloadStatus.DOWNLOADING,
                            statusNote = "$step ($pct%)"
                        )
                    }
                    syncNotification()
                }
                if (effectiveUrl.isBlank()) {
                    throw IOException("Converter returned empty download URL")
                }
                updateItem(downloadId) {
                    it.copy(
                        remoteUrl = effectiveUrl,
                        statusNote = "Downloading…"
                    )
                }
                item = _downloads.value.firstOrNull { it.id == downloadId } ?: item
            }

            val (response, rangeReset) = openDownloadResponseWithFallback(
                url = effectiveUrl,
                existingBytes = existingBytes
            )
            if (rangeReset) {
                runCatching { partFile.delete() }
                existingBytes = 0L
            }

            response.use { resp ->
                if (!resp.isSuccessful) {
                    throw IOException("Server returned HTTP ${resp.code}.")
                }

                val body = resp.body ?: throw IOException("Empty download stream")
                val isPartial = resp.code == 206
                val append = isPartial && existingBytes > 0L
                val startOffset = if (append) existingBytes else 0L
                val contentRangeTotal = parseTotalBytesFromContentRange(resp.header("Content-Range"))
                val bodyLength = body.contentLength()
                val totalBytes = when {
                    contentRangeTotal > 0L -> contentRangeTotal
                    bodyLength > 0L -> startOffset + bodyLength
                    item.totalBytes > startOffset -> item.totalBytes
                    else -> -1L
                }

                updateItem(downloadId) {
                    it.copy(
                        downloadedBytes = startOffset,
                        totalBytes = totalBytes,
                        statusNote = null,
                        status = DownloadStatus.DOWNLOADING
                    )
                }

                var downloaded = startOffset
                var windowBytes = 0L
                var windowStartMs = System.currentTimeMillis()
                var lastEmitMs = 0L
                var inspectedMagicBytes = append

                body.byteStream().use { input ->
                    FileOutputStream(partFile, append).use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            if (activeJobs[downloadId]?.isCancelled == true) {
                                throw CancellationException("Paused")
                            }
                            val read = input.read(buffer)
                            if (read == -1) break

                            if (!inspectedMagicBytes && read > 0) {
                                inspectedMagicBytes = true
                                val headText = String(buffer, 0, minOf(read, 512), Charsets.UTF_8)
                                    .trimStart()
                                    .lowercase(Locale.US)
                                if (headText.startsWith("<!doctype") ||
                                    headText.startsWith("<html") ||
                                    headText.startsWith("<head")
                                ) {
                                    throw IOException("Media server returned an invalid page.")
                                }
                            }

                            output.write(buffer, 0, read)
                            downloaded += read
                            windowBytes += read

                            val now = System.currentTimeMillis()
                            val elapsedMs = now - windowStartMs
                            if (now - lastEmitMs >= 450L) {
                                val speed = if (elapsedMs > 0L) (windowBytes * 1000L) / elapsedMs else 0L
                                if (elapsedMs >= 1600L) {
                                    windowBytes = 0L
                                    windowStartMs = now
                                }
                                updateItem(downloadId) {
                                    it.copy(
                                        downloadedBytes = downloaded,
                                        totalBytes = if (totalBytes > 0L) totalBytes else -1L,
                                        speedBytesPerSec = speed,
                                        statusNote = null,
                                        status = DownloadStatus.DOWNLOADING
                                    )
                                }
                                syncNotification()
                                lastEmitMs = now
                            }
                        }
                        output.flush()
                    }
                }

                if (downloaded <= 0L) {
                    throw IOException("Downloaded file is empty")
                }

                if (finalFile.exists()) finalFile.delete()
                val moved = partFile.renameTo(finalFile)
                if (!moved) {
                    partFile.copyTo(finalFile, overwrite = true)
                    partFile.delete()
                }

                if (item.providerId.startsWith("youtube", ignoreCase = true)) {
                    exportCopyToPublicDownloads(finalFile, item)
                }

                val finalSize = finalFile.length().coerceAtLeast(downloaded)
                val now = System.currentTimeMillis()
                updateItem(downloadId) {
                    val done = it.copy(
                        downloadedBytes = finalSize,
                        totalBytes = finalSize,
                        speedBytesPerSec = 0L,
                        status = DownloadStatus.COMPLETED,
                        errorMessage = null,
                        statusNote = null,
                        completedAtMillis = now
                    )
                    finishedItem = done
                    done
                }
            }
        } catch (_: CancellationException) {
            // Paused or deleted cleanly
        } catch (t: Throwable) {
            val msg = t.message?.takeIf { it.isNotBlank() } ?: "Download failed"
            updateItem(downloadId) {
                it.copy(
                    status = DownloadStatus.FAILED,
                    speedBytesPerSec = 0L,
                    statusNote = null,
                    errorMessage = msg
                )
            }
        } finally {
            activeJobs.remove(downloadId)
            finishedItem?.let { done ->
                MovieDownloadService.notifyCompleted(appContext, done)
            }
            syncNotification()
        }
    }

    private fun exportCopyToPublicDownloads(sourceFile: File, item: OfflineDownloadItem) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return
        runCatching {
            val resolver = appContext.contentResolver
            val cleanExt = item.mimeExt.trim().lowercase(Locale.US).ifBlank {
                if (item.mediaType == DownloadMediaType.VIDEO) "mp4" else "mp3"
            }
            val mimeType = when (cleanExt) {
                "mp3" -> "audio/mpeg"
                "m4a" -> "audio/mp4"
                "webm" -> "video/webm"
                "mkv" -> "video/x-matroska"
                else -> "video/mp4"
            }
            val displayName = sanitizeFileName("${item.title}_${item.quality}", cleanExt)
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, displayName)
                put(MediaStore.Downloads.MIME_TYPE, mimeType)
                put(MediaStore.Downloads.RELATIVE_PATH, "${Environment.DIRECTORY_DOWNLOADS}/CricPlay")
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    sourceFile.inputStream().use { input ->
                        input.copyTo(out)
                    }
                }
                resolver.update(
                    uri,
                    ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) },
                    null,
                    null
                )
            } catch (_: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
            }
        }
    }

    private fun updateItem(downloadId: String, transform: (OfflineDownloadItem) -> OfflineDownloadItem) {
        synchronized(listLock) {
            val current = _downloads.value
            val idx = current.indexOfFirst { it.id == downloadId }
            if (idx < 0) return
            val mutable = current.toMutableList()
            val updatedItem = transform(mutable[idx])
            mutable[idx] = updatedItem
            _downloads.value = mutable
            if (updatedItem.status != current[idx].status ||
                updatedItem.status == DownloadStatus.COMPLETED ||
                updatedItem.status == DownloadStatus.FAILED ||
                updatedItem.status == DownloadStatus.PAUSED
            ) {
                persistMetadata(mutable)
            }
        }
    }

    private fun syncNotification() {
        val activeList = _downloads.value.filter {
            it.status == DownloadStatus.DOWNLOADING || it.status == DownloadStatus.QUEUED
        }
        if (activeList.isEmpty()) {
            MovieDownloadService.stopProgress(appContext)
        } else {
            val primary = activeList.firstOrNull { it.status == DownloadStatus.DOWNLOADING } ?: activeList.first()
            MovieDownloadService.startOrUpdateProgress(
                context = appContext,
                primaryItem = primary,
                activeCount = activeList.size
            )
        }
    }

    private fun loadMetadataFromDisk(): List<OfflineDownloadItem> {
        val file = metadataFile
        if (!file.exists()) return emptyList()
        return runCatching {
            val raw = com.example.security.CricPlaySecureStorage.readEncryptedFile(
                appContext,
                file,
                METADATA_FILE_NAME
            )
            decodeMetadataJson(raw)
        }.getOrDefault(emptyList())
    }

    private fun persistMetadata(items: List<OfflineDownloadItem>) {
        runCatching {
            com.example.security.CricPlaySecureStorage.writeEncryptedFile(
                appContext,
                metadataFile,
                METADATA_FILE_NAME,
                encodeMetadataJson(items)
            )
        }
    }

    companion object {
        private const val METADATA_FILE_NAME = "offline_downloads_index.json"

        @Volatile
        private var instance: OfflineDownloadManager? = null

        fun getInstance(context: Context): OfflineDownloadManager {
            return instance ?: synchronized(this) {
                instance ?: OfflineDownloadManager(context.applicationContext).also { instance = it }
            }
        }

        private val AUDIO_EXTENSIONS = setOf("mp3", "m4a", "aac", "ogg", "wav", "flac")
        private val VIDEO_EXTENSIONS = setOf("mp4", "webm", "mkv", "mov")

        fun isPlayableAudioFile(item: OfflineDownloadItem): Boolean {
            val ext = item.mimeExt.trim().lowercase(Locale.US).removePrefix(".")
            return item.mediaType == DownloadMediaType.MUSIC &&
                (ext in AUDIO_EXTENSIONS ||
                    item.providerId.equals("music", ignoreCase = true) ||
                    item.providerId.equals("youtube_audio", ignoreCase = true))
        }

        fun isPlayableVideoFile(item: OfflineDownloadItem): Boolean {
            val ext = item.mimeExt.trim().lowercase(Locale.US).removePrefix(".")
            return item.mediaType == DownloadMediaType.VIDEO &&
                (ext in VIDEO_EXTENSIONS || item.providerId.equals("youtube_video", ignoreCase = true))
        }

        fun parseTotalBytesFromContentRange(header: String?): Long {
            if (header.isNullOrBlank()) return -1L
            val totalStr = header.substringAfter('/', "").trim()
            if (totalStr == "*" || totalStr.isEmpty()) return -1L
            return totalStr.toLongOrNull() ?: -1L
        }

        fun normalizeExt(mimeExt: String, remoteUrl: String): String {
            val candidate = mimeExt.trim().lowercase(Locale.US).removePrefix(".")
            if (candidate in AUDIO_EXTENSIONS || candidate in VIDEO_EXTENSIONS) {
                return candidate
            }
            val cleanPath = remoteUrl.substringBefore('?').lowercase(Locale.US)
            return when {
                cleanPath.endsWith(".mp3") -> "mp3"
                cleanPath.endsWith(".m4a") -> "m4a"
                cleanPath.endsWith(".aac") -> "aac"
                cleanPath.endsWith(".ogg") -> "ogg"
                cleanPath.endsWith(".wav") -> "wav"
                cleanPath.endsWith(".flac") -> "flac"
                cleanPath.endsWith(".webm") -> "webm"
                cleanPath.endsWith(".mkv") -> "mkv"
                else -> "m4a"
            }
        }

        fun sanitizeFileName(raw: String, ext: String): String {
            val cleanBase = raw
                .replace(Regex("[^a-zA-Z0-9._-]"), "_")
                .replace(Regex("_+"), "_")
                .trim('_')
                .take(72)
                .ifBlank { "cricplay_media" }
            return "$cleanBase.$ext"
        }

        fun formatBytes(bytes: Long): String {
            if (bytes <= 0L) return "0 MB"
            val kb = 1024.0
            val mb = kb * 1024.0
            val gb = mb * 1024.0
            return when {
                bytes >= gb -> String.format(Locale.US, "%.2f GB", bytes / gb)
                bytes >= mb -> String.format(Locale.US, "%.1f MB", bytes / mb)
                bytes >= kb -> String.format(Locale.US, "%.0f KB", bytes / kb)
                else -> "$bytes B"
            }
        }

        fun formatSpeed(bytesPerSec: Long): String {
            if (bytesPerSec <= 0L) return "0 KB/s"
            val kb = 1024.0
            val mb = kb * 1024.0
            return when {
                bytesPerSec >= mb -> String.format(Locale.US, "%.1f MB/s", bytesPerSec / mb)
                bytesPerSec >= kb -> String.format(Locale.US, "%.0f KB/s", bytesPerSec / kb)
                else -> "$bytesPerSec B/s"
            }
        }

        fun formatEta(totalBytes: Long, downloadedBytes: Long, speedBytesPerSec: Long): String {
            if (totalBytes <= 0L || speedBytesPerSec <= 0L || downloadedBytes >= totalBytes) return ""
            val sec = ((totalBytes - downloadedBytes) / speedBytesPerSec).coerceAtLeast(1L)
            return when {
                sec >= 3600 -> "${sec / 3600}h ${(sec % 3600) / 60}m left"
                sec >= 60 -> "${sec / 60}m ${sec % 60}s left"
                else -> "${sec}s left"
            }
        }

        fun isLocalOfflineUri(url: String): Boolean {
            val trimmed = url.trim().lowercase(Locale.US)
            return trimmed.startsWith("file://") ||
                trimmed.startsWith("content://") ||
                trimmed.startsWith("/")
        }

        internal fun encodeMetadataJson(items: List<OfflineDownloadItem>): String {
            val arr = JSONArray()
            items.forEach { item ->
                arr.put(
                    JSONObject().apply {
                        put("id", item.id)
                        put("title", item.title)
                        put("subtitle", item.subtitle)
                        put("posterUrl", item.posterUrl ?: "")
                        put("providerId", item.providerId)
                        put("quality", item.quality)
                        put("serverName", item.serverName)
                        put("remoteUrl", item.remoteUrl)
                        put("localFilePath", item.localFilePath)
                        put("mimeExt", item.mimeExt)
                        put("mediaType", item.mediaType.name)
                        put("downloadedBytes", item.downloadedBytes)
                        put("totalBytes", item.totalBytes)
                        put("status", item.status.name)
                        put("errorMessage", item.errorMessage ?: "")
                        put("createdAtMillis", item.createdAtMillis)
                        put("completedAtMillis", item.completedAtMillis ?: -1L)
                    }
                )
            }
            return arr.toString()
        }

        internal fun decodeMetadataJson(raw: String): List<OfflineDownloadItem> {
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            return buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "").trim()
                    val remoteUrl = obj.optString("remoteUrl", "").trim()
                    val localPath = obj.optString("localFilePath", "").trim()
                    if (id.isEmpty() || remoteUrl.isEmpty() || localPath.isEmpty()) continue
                    val mimeExt = obj.optString("mimeExt", "m4a").lowercase(Locale.US)
                    val providerId = obj.optString("providerId", "music")
                    val rawType = obj.optString("mediaType", "")

                    val mediaType = when {
                        rawType.equals("VIDEO", ignoreCase = true) ||
                            providerId.equals("youtube_video", ignoreCase = true) -> DownloadMediaType.VIDEO
                        rawType.equals("MUSIC", ignoreCase = true) ||
                            providerId.equals("music", ignoreCase = true) ||
                            providerId.equals("youtube_audio", ignoreCase = true) ||
                            mimeExt in AUDIO_EXTENSIONS -> DownloadMediaType.MUSIC
                        else -> continue
                    }

                    val status = runCatching {
                        DownloadStatus.valueOf(obj.optString("status", DownloadStatus.PAUSED.name))
                    }.getOrDefault(DownloadStatus.PAUSED)
                    val completedAt = obj.optLong("completedAtMillis", -1L).takeIf { it > 0L }
                    add(
                        OfflineDownloadItem(
                            id = id,
                            title = obj.optString("title", "Media"),
                            subtitle = obj.optString("subtitle", ""),
                            posterUrl = obj.optString("posterUrl", "").ifBlank { null },
                            providerId = providerId,
                            quality = obj.optString("quality", ""),
                            serverName = obj.optString("serverName", "CricPlay"),
                            remoteUrl = remoteUrl,
                            localFilePath = localPath,
                            mimeExt = mimeExt,
                            mediaType = mediaType,
                            downloadedBytes = obj.optLong("downloadedBytes", 0L),
                            totalBytes = obj.optLong("totalBytes", -1L),
                            status = status,
                            errorMessage = obj.optString("errorMessage", "").ifBlank { null },
                            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
                            completedAtMillis = completedAt
                        )
                    )
                }
            }
        }
    }
}
